"""Stored files: case photos (private) and published artifacts (public downloads).

Two backends, chosen by STORAGE_BACKEND:
- "disk" (default): files under STORAGE_DIR. Simple, and serves Range requests for large files.
- "db": bytes in the database's `blob` table. For free hosting tiers whose disk is wiped on every
  restart: the free Postgres keeps photos and the 4 MB vision model. (The ~1 GB assistant model is
  never stored here; the manifest points phones at Hugging Face for it.)
"""
import hashlib
import io
from pathlib import Path
from fastapi.responses import FileResponse, Response
from PIL import Image, UnidentifiedImageError
from sqlalchemy import select
from .config import settings
from .db import SessionLocal
from .models import Blob


class BadImage(ValueError):
    pass


def _root() -> Path:
    settings.storage_dir.mkdir(parents=True, exist_ok=True)
    return settings.storage_dir


def _disk_path(key: str) -> Path:
    path = (_root() / key).resolve()
    if _root().resolve() not in path.parents:  # no "../" escapes
        raise FileNotFoundError(key)
    return path


def put(key: str, data: bytes, content_type: str) -> None:
    if settings.storage_backend == "db":
        with SessionLocal() as db:
            db.merge(Blob(key=key, data=data, content_type=content_type))
            db.commit()
    else:
        path = _disk_path(key)
        path.parent.mkdir(parents=True, exist_ok=True)
        tmp = path.with_suffix(path.suffix + ".tmp")
        tmp.write_bytes(data)
        tmp.replace(path)


def get(key: str) -> bytes:
    if settings.storage_backend == "db":
        with SessionLocal() as db:
            data = db.scalar(select(Blob.data).where(Blob.key == key))
        if data is None:
            raise FileNotFoundError(key)
        return data
    return _disk_path(key).read_bytes()


def serve(key: str, content_type: str, cache: str) -> Response:
    if settings.storage_backend == "db":
        return Response(get(key), media_type=content_type, headers={"Cache-Control": cache})
    path = _disk_path(key)
    if not path.is_file():
        raise FileNotFoundError(key)
    return FileResponse(path, media_type=content_type, headers={"Cache-Control": cache})  # supports Range


def save_case_image(case_id: str, data: bytes) -> str:
    """Validates a JPEG and re-encodes it, which drops EXIF (GPS, phone model) before it is stored."""
    try:
        img = Image.open(io.BytesIO(data))
        if img.format != "JPEG":
            raise BadImage("image must be a JPEG")
        img = img.convert("RGB")
    except (UnidentifiedImageError, OSError) as e:
        raise BadImage("not a readable image") from e
    if max(img.size) > 4096:
        raise BadImage("image too large")
    out = io.BytesIO()
    img.save(out, "JPEG", quality=90)
    key = f"cases/{case_id[:2]}/{case_id}.jpg"
    put(key, out.getvalue(), "image/jpeg")
    return key


def publish_artifact_file(kind: str, version: str, src: Path) -> tuple[str, str, int]:
    """Stores a file as a public artifact. Returns (relative url, sha256, size)."""
    data = src.read_bytes()
    key = f"artifacts/{kind}/{version}/{src.name}"
    put(key, data, "application/octet-stream")
    return f"/files/{key}", hashlib.sha256(data).hexdigest(), len(data)
