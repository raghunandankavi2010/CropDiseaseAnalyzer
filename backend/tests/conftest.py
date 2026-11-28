import os
import tempfile

# Settings are read at import time, so point them at a throwaway folder before importing the app.
_tmp = tempfile.mkdtemp(prefix="croptriage-test-")
os.environ["DATABASE_URL"] = f"sqlite:///{_tmp}/test.db"
os.environ["STORAGE_DIR"] = f"{_tmp}/files"
os.environ.setdefault("STORAGE_BACKEND", "disk")  # CI runs the suite twice: disk and db

import pytest  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402
from app.db import Base, SessionLocal, engine  # noqa: E402
from app.main import app  # noqa: E402
from app.models import Reviewer  # noqa: E402
from app.routes import api  # noqa: E402
from app.security import hash_password  # noqa: E402


@pytest.fixture(autouse=True)
def fresh_db():
    Base.metadata.drop_all(engine)
    Base.metadata.create_all(engine)
    api._uploads.clear()
    yield


@pytest.fixture
def client():
    return TestClient(app)


@pytest.fixture
def admin(client):
    with SessionLocal() as db:
        db.add(Reviewer(email="admin@example.org", password_hash=hash_password("correct horse 1"), is_admin=True))
        db.commit()
    r = client.post("/portal/login", data={"email": "admin@example.org", "password": "correct horse 1"}, follow_redirects=False)
    assert r.status_code == 303
    return client
