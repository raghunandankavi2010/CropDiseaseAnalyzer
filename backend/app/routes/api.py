"""The /v1 API used by the Android app."""
import time
from collections import defaultdict, deque
from datetime import datetime, timezone
from fastapi import APIRouter, Depends, File, Form, Header, HTTPException, Query, Response, UploadFile
from pydantic import ValidationError
from sqlalchemy import func, select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session
from .. import schemas
from ..config import settings
from ..db import get_db
from ..models import Artifact, Case, Device, new_id, now
from ..security import check_api_key, hash_api_key, new_api_key
from ..storage import BadImage, save_case_image

router = APIRouter(prefix="/v1")

# shortcut: per-process memory; use Redis or the database when running more than one API process.
_uploads: dict[str, deque] = defaultdict(deque)


def _rate_limited(device_id: str) -> bool:
    q, t = _uploads[device_id], time.monotonic()
    while q and t - q[0] > 3600:
        q.popleft()
    if len(q) >= settings.uploads_per_device_per_hour:
        return True
    q.append(t)
    return False


def current_device(
    x_device_id: str = Header(..., max_length=36),
    x_api_key: str = Header(..., max_length=128),
    db: Session = Depends(get_db),
) -> Device:
    device = db.get(Device, x_device_id)
    if device is None or not check_api_key(x_api_key, device.api_key_hash):
        raise HTTPException(401, "unknown device or key")
    device.last_seen_at = now()
    db.commit()
    return device


@router.post("/devices", response_model=schemas.RegisterResponse, status_code=201)
def register(db: Session = Depends(get_db)):
    key = new_api_key()
    device = Device(api_key_hash=hash_api_key(key))
    db.add(device)
    db.commit()
    return schemas.RegisterResponse(device_id=device.id, api_key=key)


@router.post("/cases", response_model=schemas.CaseCreated, status_code=201)
async def upload_case(
    response: Response,
    meta: str = Form(..., max_length=4096),
    image: UploadFile = File(...),
    device: Device = Depends(current_device),
    db: Session = Depends(get_db),
):
    try:
        m = schemas.CaseMeta.model_validate_json(meta)
    except ValidationError as e:
        raise HTTPException(422, e.errors(include_url=False, include_context=False))

    existing = db.scalar(select(Case).where(Case.device_id == device.id, Case.client_case_id == m.client_case_id))
    if existing:  # a retry after a dropped connection: same answer, no duplicate
        response.status_code = 200
        return schemas.CaseCreated(id=existing.id, client_case_id=existing.client_case_id, status=existing.status)

    if _rate_limited(device.id):
        raise HTTPException(429, "too many uploads, try later")
    data = await image.read(settings.max_image_bytes + 1)
    if len(data) > settings.max_image_bytes:
        raise HTTPException(413, "image too large")

    case_id = new_id()
    try:
        image_key = save_case_image(case_id, data)  # validates and strips EXIF before anything is recorded
    except BadImage as e:
        raise HTTPException(415, str(e))
    case = Case(
        id=case_id, client_case_id=m.client_case_id, device_id=device.id, image_key=image_key, crop=m.crop,
        top=[p.model_dump() for p in m.top], model_version=m.model_version, app_version=m.app_version,
        lang=m.lang, captured_at=m.captured_at,
    )
    db.add(case)
    try:
        db.commit()
    except IntegrityError:  # the same case arrived twice at once; the other request stored it
        db.rollback()
        existing = db.scalar(select(Case).where(Case.device_id == device.id, Case.client_case_id == m.client_case_id))
        response.status_code = 200
        return schemas.CaseCreated(id=existing.id, client_case_id=existing.client_case_id, status=existing.status)
    return schemas.CaseCreated(id=case.id, client_case_id=case.client_case_id, status=case.status)


@router.get("/cases", response_model=schemas.VerdictPage)
def verdicts(
    since: datetime | None = Query(None),
    device: Device = Depends(current_device),
    db: Session = Depends(get_db),
):
    server_time = now()
    q = select(Case).where(Case.device_id == device.id)
    if since is not None:
        if since.tzinfo is None:
            since = since.replace(tzinfo=timezone.utc)
        q = q.where(Case.updated_at > since)
    cases = db.scalars(q.order_by(Case.updated_at).limit(500)).all()
    return schemas.VerdictPage(
        cases=[schemas.Verdict(client_case_id=c.client_case_id, status=c.status, expert_label=c.expert_label, expert_note=c.expert_note) for c in cases],
        server_time=server_time,
    )


@router.get("/manifest", response_model=schemas.Manifest)
def manifest(db: Session = Depends(get_db)):
    latest = select(Artifact.kind, func.max(Artifact.published_at).label("t")).group_by(Artifact.kind).subquery()
    rows = db.scalars(select(Artifact).join(latest, (Artifact.kind == latest.c.kind) & (Artifact.published_at == latest.c.t))).all()
    return schemas.Manifest(artifacts=[
        schemas.ArtifactOut(kind=a.kind, version=a.version, url=a.url, sha256=a.sha256, size_bytes=a.size_bytes,
                            min_app_version=a.min_app_version, meta=a.meta) for a in rows])
