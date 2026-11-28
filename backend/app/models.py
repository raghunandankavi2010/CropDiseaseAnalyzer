import uuid
from datetime import datetime, timezone
from sqlalchemy import JSON, BigInteger, Boolean, DateTime, ForeignKey, Integer, LargeBinary, String, Text, UniqueConstraint
from sqlalchemy.orm import Mapped, mapped_column
from .db import Base


def now() -> datetime:
    return datetime.now(timezone.utc)


def new_id() -> str:
    return str(uuid.uuid4())


class Device(Base):
    """An anonymous app install. Only a hash of its API key is stored."""
    __tablename__ = "device"
    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=new_id)
    api_key_hash: Mapped[str] = mapped_column(String(64))
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=now)
    last_seen_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=now)


class Case(Base):
    """A photo the phone was unsure about, waiting for (or answered by) an expert."""
    __tablename__ = "case"
    __table_args__ = (UniqueConstraint("device_id", "client_case_id", name="uq_case_device_client"),)
    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=new_id)
    client_case_id: Mapped[str] = mapped_column(String(64))
    device_id: Mapped[str] = mapped_column(ForeignKey("device.id"), index=True)
    image_key: Mapped[str] = mapped_column(String(255))
    crop: Mapped[str] = mapped_column(String(32))
    top: Mapped[list] = mapped_column(JSON)
    model_version: Mapped[str] = mapped_column(String(64))
    app_version: Mapped[str] = mapped_column(String(32))
    lang: Mapped[str] = mapped_column(String(8))
    captured_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    status: Mapped[str] = mapped_column(String(16), default="new", index=True)  # new | reviewed
    expert_label: Mapped[str | None] = mapped_column(String(64))
    expert_note: Mapped[str | None] = mapped_column(Text)
    use_for_training: Mapped[bool] = mapped_column(Boolean, default=False)
    reviewer_id: Mapped[str | None] = mapped_column(ForeignKey("reviewer.id"))
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=now)
    reviewed_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True))
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=now, index=True)


class Artifact(Base):
    """A downloadable model or knowledge base. The newest per kind is what /v1/manifest offers."""
    __tablename__ = "artifact"
    __table_args__ = (UniqueConstraint("kind", "version", name="uq_artifact_kind_version"),)
    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    kind: Mapped[str] = mapped_column(String(16))  # vision | kb | slm
    version: Mapped[str] = mapped_column(String(64))
    url: Mapped[str] = mapped_column(String(512))
    sha256: Mapped[str] = mapped_column(String(64))
    size_bytes: Mapped[int] = mapped_column(BigInteger)
    min_app_version: Mapped[int] = mapped_column(Integer, default=0)
    meta: Mapped[dict | None] = mapped_column(JSON)
    published_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=now)


class Reviewer(Base):
    __tablename__ = "reviewer"
    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=new_id)
    email: Mapped[str] = mapped_column(String(255), unique=True)
    password_hash: Mapped[str] = mapped_column(String(255))
    is_admin: Mapped[bool] = mapped_column(Boolean, default=False)


class Blob(Base):
    """File bytes when STORAGE_BACKEND=db (see storage.py)."""
    __tablename__ = "blob"
    key: Mapped[str] = mapped_column(String(255), primary_key=True)
    data: Mapped[bytes] = mapped_column(LargeBinary)
    content_type: Mapped[str] = mapped_column(String(64))
