"""Settings from environment variables, read once. Defaults suit local development only."""
import os
from dataclasses import dataclass, field
from pathlib import Path


def _db_url(url: str) -> str:
    # Hosts hand out "postgres://..." URLs; SQLAlchemy needs the driver named.
    for prefix in ("postgres://", "postgresql://"):
        if url.startswith(prefix):
            return "postgresql+psycopg://" + url[len(prefix):]
    return url


@dataclass(frozen=True)
class Settings:
    database_url: str = field(default_factory=lambda: _db_url(os.getenv("DATABASE_URL", "sqlite:///./data/croptriage.db")))
    storage_backend: str = field(default_factory=lambda: os.getenv("STORAGE_BACKEND", "disk"))  # disk | db
    storage_dir: Path = field(default_factory=lambda: Path(os.getenv("STORAGE_DIR", "./data/files")))
    # Signs the reviewer session cookie. Must be set to a long random value in production.
    secret_key: str = field(default_factory=lambda: os.getenv("SECRET_KEY", "dev-only-change-me"))
    secure_cookies: bool = field(default_factory=lambda: os.getenv("SECURE_COOKIES", "0") == "1")
    max_image_bytes: int = 2 * 1024 * 1024
    uploads_per_device_per_hour: int = 60


settings = Settings()
