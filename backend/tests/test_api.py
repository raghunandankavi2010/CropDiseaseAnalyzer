import io
import json
import zipfile
from datetime import datetime, timezone
from PIL import Image
from app.db import SessionLocal
from app.models import Artifact


def jpeg(with_exif: bool = False) -> bytes:
    buf = io.BytesIO()
    img = Image.new("RGB", (64, 48), (40, 120, 40))
    if with_exif:
        exif = Image.Exif()
        exif[0x010F] = "SecretPhoneMaker"  # Make
        img.save(buf, "JPEG", exif=exif)
    else:
        img.save(buf, "JPEG")
    return buf.getvalue()


def register(client):
    r = client.post("/v1/devices")
    assert r.status_code == 201
    body = r.json()
    return {"X-Device-Id": body["device_id"], "X-Api-Key": body["api_key"]}


def meta(case_id="case-0001-abcd", **kw):
    m = {"client_case_id": case_id, "crop": "tomato", "top": [{"label": "tomato_late_blight", "confidence": 0.41}],
         "model_version": "tomato-mnv3l-v1", "app_version": "1.0.0", "lang": "kn", "captured_at": "2026-11-28T10:00:00Z"}
    m.update(kw)
    return json.dumps(m)


def upload(client, headers, case_id="case-0001-abcd", data=None):
    return client.post("/v1/cases", headers=headers, data={"meta": meta(case_id)},
                       files={"image": ("x.jpg", data if data is not None else jpeg(), "image/jpeg")})


def test_upload_is_idempotent(client):
    h = register(client)
    first = upload(client, h)
    assert first.status_code == 201
    retry = upload(client, h)
    assert retry.status_code == 200
    assert retry.json()["id"] == first.json()["id"]


def test_wrong_key_is_rejected(client):
    h = register(client)
    h["X-Api-Key"] = "nope"
    assert upload(client, h).status_code == 401


def test_non_jpeg_is_rejected(client):
    h = register(client)
    buf = io.BytesIO()
    Image.new("RGB", (8, 8)).save(buf, "PNG")
    assert upload(client, h, data=buf.getvalue()).status_code == 415


def test_bad_meta_is_422(client):
    h = register(client)
    r = client.post("/v1/cases", headers=h, data={"meta": '{"crop": "tomato"}'}, files={"image": ("x.jpg", jpeg(), "image/jpeg")})
    assert r.status_code == 422


def test_rate_limit(client):
    h = register(client)
    for i in range(60):
        assert upload(client, h, case_id=f"case-{i:04d}-rate").status_code == 201
    assert upload(client, h, case_id="case-9999-rate").status_code == 429


def test_exif_is_stripped(client, admin):
    h = register(client)
    case_id = upload(client, h, data=jpeg(with_exif=True)).json()["id"]
    img = admin.get(f"/portal/images/{case_id}")
    assert img.status_code == 200
    assert b"SecretPhoneMaker" not in img.content


def test_portal_needs_login(client):
    r = client.get("/portal", follow_redirects=False)
    assert r.status_code == 303 and r.headers["location"] == "/portal/login"
    assert client.get("/portal/images/whatever", follow_redirects=False).status_code == 303


def test_expert_verdict_reaches_the_phone(client, admin):
    h = register(client)
    since = datetime.now(timezone.utc).isoformat()
    case_id = upload(client, h).json()["id"]
    assert "tomato_late_blight" in admin.get("/portal").text

    r = admin.post(f"/portal/cases/{case_id}", data={"label": "tomato_early_blight", "note": "Early blight. Remove lower leaves.",
                                                    "use_for_training": "true"}, follow_redirects=False)
    assert r.status_code == 303

    page = client.get("/v1/cases", headers=h, params={"since": since}).json()
    [v] = page["cases"]
    assert v == {"client_case_id": "case-0001-abcd", "status": "reviewed", "expert_label": "tomato_early_blight",
                 "expert_note": "Early blight. Remove lower leaves."}
    # Polling again from the returned server_time gives nothing new.
    assert client.get("/v1/cases", headers=h, params={"since": page["server_time"]}).json()["cases"] == []


def test_unknown_label_is_rejected(client, admin):
    h = register(client)
    case_id = upload(client, h).json()["id"]
    assert admin.post(f"/portal/cases/{case_id}", data={"label": "made_up"}).status_code == 422


def test_devices_only_see_their_own_cases(client):
    a, b = register(client), register(client)
    upload(client, a)
    assert client.get("/v1/cases", headers=b).json()["cases"] == []


def test_manifest_offers_newest_per_kind(client):
    with SessionLocal() as db:
        for v, t in (("v1", "2026-01-01T00:00:00+00:00"), ("v2", "2026-02-01T00:00:00+00:00")):
            db.add(Artifact(kind="vision", version=v, url=f"/files/artifacts/vision/{v}/model.tflite", sha256="0" * 64,
                            size_bytes=10, meta={"version": v, "labels": ["a"]}, published_at=datetime.fromisoformat(t)))
        db.add(Artifact(kind="kb", version="2026.11.28-1", url="/files/artifacts/kb/x/kb.json", sha256="1" * 64, size_bytes=5))
        db.commit()
    arts = {a["kind"]: a for a in client.get("/v1/manifest").json()["artifacts"]}
    assert arts["vision"]["version"] == "v2" and arts["kb"]["version"] == "2026.11.28-1"


def test_export_contains_labelled_photos(client, admin):
    h = register(client)
    case_id = upload(client, h).json()["id"]
    admin.post(f"/portal/cases/{case_id}", data={"label": "tomato_leaf_mold", "use_for_training": "true"})
    z = zipfile.ZipFile(io.BytesIO(admin.get("/portal/export.zip").content))
    assert f"images/tomato_leaf_mold/{case_id}.jpg" in z.namelist()
    assert "tomato_leaf_mold" in z.read("labels.csv").decode()


def test_published_artifact_downloads_with_matching_hash(client, tmp_path):
    import hashlib
    from app.storage import publish_artifact_file
    src = tmp_path / "model.tflite"
    src.write_bytes(b"\x00tflite-bytes" * 1000)
    url, sha, size = publish_artifact_file("vision", "v9", src)
    r = client.get(url)
    assert r.status_code == 200 and len(r.content) == size and hashlib.sha256(r.content).hexdigest() == sha
    assert client.get("/files/artifacts/../../etc/passwd").status_code == 404
