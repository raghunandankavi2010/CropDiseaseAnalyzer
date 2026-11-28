"""The expert portal: server-rendered pages for reviewers to label uncertain cases."""
import csv
import io
import zipfile
from datetime import datetime
from fastapi import APIRouter, Depends, Form, HTTPException, Request
from fastapi.responses import HTMLResponse, RedirectResponse, StreamingResponse
from fastapi.templating import Jinja2Templates
from pathlib import Path
from sqlalchemy import func, select
from sqlalchemy.orm import Session
from ..db import get_db
from ..models import Artifact, Case, Reviewer, now
from ..security import check_password, hash_password
from ..storage import get, serve

router = APIRouter(prefix="/portal")
templates = Jinja2Templates(directory=str(Path(__file__).resolve().parent.parent / "templates"))

# Used when no vision model has been published yet; otherwise the labels come from the newest model.
DEFAULT_LABELS = [
    "tomato_bacterial_spot", "tomato_early_blight", "tomato_healthy", "tomato_late_blight", "tomato_leaf_mold",
    "tomato_septoria_leaf_spot", "tomato_spider_mites", "tomato_target_spot", "tomato_mosaic_virus",
    "tomato_yellow_leaf_curl_virus", "unknown",
]
EXTRA_LABELS = ["other_disease", "pest_damage", "nutrient_deficiency", "not_a_leaf", "bad_photo"]


class LoginRequired(Exception):
    pass


def reviewer(request: Request, db: Session = Depends(get_db)) -> Reviewer:
    rid = request.session.get("reviewer_id")
    r = db.get(Reviewer, rid) if rid else None
    if r is None:
        raise LoginRequired()
    return r


def labels(db: Session) -> list[str]:
    a = db.scalar(select(Artifact).where(Artifact.kind == "vision").order_by(Artifact.published_at.desc()).limit(1))
    base = (a.meta or {}).get("labels") if a else None
    return list(base or DEFAULT_LABELS) + EXTRA_LABELS


@router.get("/login", response_class=HTMLResponse)
def login_page(request: Request):
    return templates.TemplateResponse(request, "login.html", {"error": None})


@router.post("/login")
def login(request: Request, email: str = Form(...), password: str = Form(...), db: Session = Depends(get_db)):
    r = db.scalar(select(Reviewer).where(Reviewer.email == email.strip().lower()))
    if r is None or not check_password(password, r.password_hash):
        return templates.TemplateResponse(request, "login.html", {"error": "Wrong email or password"}, status_code=401)
    request.session["reviewer_id"] = r.id
    return RedirectResponse("/portal", status_code=303)


@router.post("/logout")
def logout(request: Request):
    request.session.clear()
    return RedirectResponse("/portal/login", status_code=303)


@router.get("", response_class=HTMLResponse)
def queue(request: Request, status: str = "new", crop: str | None = None, me: Reviewer = Depends(reviewer), db: Session = Depends(get_db)):
    q = select(Case).where(Case.status == status)
    if crop:
        q = q.where(Case.crop == crop)
    q = q.order_by(Case.created_at.asc() if status == "new" else Case.reviewed_at.desc()).limit(200)
    counts = dict(db.execute(select(Case.status, func.count()).group_by(Case.status)).all())
    return templates.TemplateResponse(request, "queue.html", {
        "cases": db.scalars(q).all(), "status": status, "crop": crop, "counts": counts, "me": me,
    })


@router.get("/cases/{case_id}", response_class=HTMLResponse)
def case_detail(request: Request, case_id: str, me: Reviewer = Depends(reviewer), db: Session = Depends(get_db)):
    case = db.get(Case, case_id) or _404()
    return templates.TemplateResponse(request, "case.html", {"case": case, "labels": labels(db), "me": me})


@router.post("/cases/{case_id}")
def save_verdict(
    case_id: str,
    label: str = Form(..., max_length=64),
    note: str = Form("", max_length=2000),
    use_for_training: bool = Form(False),
    me: Reviewer = Depends(reviewer),
    db: Session = Depends(get_db),
):
    case = db.get(Case, case_id) or _404()
    if label not in labels(db):
        raise HTTPException(422, "unknown label")
    case.expert_label, case.expert_note = label, note.strip() or None
    case.use_for_training = use_for_training and label not in EXTRA_LABELS
    case.status, case.reviewer_id = "reviewed", me.id
    case.reviewed_at = case.updated_at = now()  # updated_at is what phones poll on
    db.commit()
    nxt = db.scalar(select(Case.id).where(Case.status == "new").order_by(Case.created_at).limit(1))
    return RedirectResponse(f"/portal/cases/{nxt}" if nxt else "/portal", status_code=303)


@router.get("/images/{case_id}")
def image(case_id: str, me: Reviewer = Depends(reviewer), db: Session = Depends(get_db)):
    case = db.get(Case, case_id) or _404()
    try:
        return serve(case.image_key, "image/jpeg", "private, max-age=3600")
    except FileNotFoundError:
        _404()


@router.get("/export.zip")
def export(me: Reviewer = Depends(reviewer), db: Session = Depends(get_db)):
    """Expert-labelled photos for retraining: images/<label>/<case>.jpg plus labels.csv."""
    if not me.is_admin:
        raise HTTPException(403, "admins only")
    cases = db.scalars(select(Case).where(Case.status == "reviewed", Case.use_for_training.is_(True))).all()
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_STORED) as z:
        rows = io.StringIO()
        w = csv.writer(rows)
        w.writerow(["path", "label", "crop", "model_prediction", "model_confidence", "model_version", "reviewed_at"])
        for c in cases:
            path = f"images/{c.expert_label}/{c.id}.jpg"
            z.writestr(path, get(c.image_key))
            top = (c.top or [{}])[0]
            w.writerow([path, c.expert_label, c.crop, top.get("label"), top.get("confidence"), c.model_version, c.reviewed_at.isoformat()])
        z.writestr("labels.csv", rows.getvalue())
    buf.seek(0)
    name = f"croptriage-labels-{datetime.now():%Y%m%d}.zip"
    return StreamingResponse(buf, media_type="application/zip", headers={"Content-Disposition": f'attachment; filename="{name}"'})


@router.get("/reviewers", response_class=HTMLResponse)
def reviewers_page(request: Request, me: Reviewer = Depends(reviewer), db: Session = Depends(get_db)):
    if not me.is_admin:
        raise HTTPException(403, "admins only")
    return templates.TemplateResponse(request, "reviewers.html", {"reviewers": db.scalars(select(Reviewer)).all(), "me": me, "error": None})


@router.post("/reviewers")
def add_reviewer(request: Request, email: str = Form(...), password: str = Form(..., min_length=10), me: Reviewer = Depends(reviewer), db: Session = Depends(get_db)):
    if not me.is_admin:
        raise HTTPException(403, "admins only")
    email = email.strip().lower()
    if db.scalar(select(Reviewer).where(Reviewer.email == email)):
        return templates.TemplateResponse(request, "reviewers.html", {"reviewers": db.scalars(select(Reviewer)).all(), "me": me, "error": "Already exists"}, status_code=409)
    db.add(Reviewer(email=email, password_hash=hash_password(password)))
    db.commit()
    return RedirectResponse("/portal/reviewers", status_code=303)


def _404():
    raise HTTPException(404, "not found")
