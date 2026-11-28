"""Wire format shared with the Android app (core/data/.../sync/ApiModels.kt)."""
from datetime import datetime
from pydantic import BaseModel, Field


class Prediction(BaseModel):
    label: str = Field(max_length=64)
    confidence: float = Field(ge=0, le=1)


class CaseMeta(BaseModel):
    client_case_id: str = Field(min_length=8, max_length=64)
    crop: str = Field(max_length=32)
    top: list[Prediction] = Field(max_length=10)
    model_version: str = Field(max_length=64)
    app_version: str = Field(max_length=32)
    lang: str = Field(max_length=8)
    captured_at: datetime


class RegisterResponse(BaseModel):
    device_id: str
    api_key: str


class CaseCreated(BaseModel):
    id: str
    client_case_id: str
    status: str


class Verdict(BaseModel):
    client_case_id: str
    status: str
    expert_label: str | None = None
    expert_note: str | None = None


class VerdictPage(BaseModel):
    cases: list[Verdict]
    server_time: datetime


class ArtifactOut(BaseModel):
    kind: str
    version: str
    url: str
    sha256: str
    size_bytes: int
    min_app_version: int = 0
    meta: dict | None = None


class Manifest(BaseModel):
    artifacts: list[ArtifactOut]
