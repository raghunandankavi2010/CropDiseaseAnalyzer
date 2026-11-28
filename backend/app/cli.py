"""Admin commands.

    python -m app.cli create-admin you@example.org
    python -m app.cli publish vision tomato-mnv3l-v2 export/model_int8.tflite --meta export/meta.json
    python -m app.cli publish kb 2026.11.28-1 kb.json
    python -m app.cli publish slm qwen3-1.7b-q4 --url https://... --sha256 ... --size ... --meta slm.json
"""
import argparse
import getpass
import json
import sys
from pathlib import Path
from sqlalchemy import select
from .db import SessionLocal
from .models import Artifact, Reviewer
from .security import hash_password
from .storage import publish_artifact_file


def create_admin(email: str) -> None:
    password = getpass.getpass("Password (10+ characters): ")
    if len(password) < 10:
        sys.exit("too short")
    with SessionLocal() as db:
        if db.scalar(select(Reviewer).where(Reviewer.email == email.lower())):
            sys.exit("exists")
        db.add(Reviewer(email=email.lower(), password_hash=hash_password(password), is_admin=True))
        db.commit()
    print("admin created")


def publish(kind: str, version: str, file: str | None, meta: str | None, url: str | None, sha256: str | None, size: int | None, min_app: int) -> None:
    meta_obj = json.loads(Path(meta).read_text()) if meta else None
    if kind == "vision":
        if not meta_obj or meta_obj.get("version") != version or not meta_obj.get("labels"):
            sys.exit("vision needs --meta meta.json whose version matches and has labels")
    if kind == "kb" and file:
        kb = json.loads(Path(file).read_text())
        if kb.get("version") != version or not kb.get("cards"):
            sys.exit("kb.json version must match and contain cards")
    if file:
        url, sha256, size = publish_artifact_file(kind, version, Path(file))
    elif not (url and sha256 and size):
        sys.exit("give a file, or --url --sha256 --size for an external download")
    with SessionLocal() as db:
        db.add(Artifact(kind=kind, version=version, url=url, sha256=sha256, size_bytes=size, min_app_version=min_app, meta=meta_obj))
        db.commit()
    print(f"published {kind} {version}: {url} ({size} bytes, sha256 {sha256[:12]}…)")


def main() -> None:
    ap = argparse.ArgumentParser(prog="python -m app.cli")
    sub = ap.add_subparsers(dest="cmd", required=True)
    a = sub.add_parser("create-admin"); a.add_argument("email")
    p = sub.add_parser("publish")
    p.add_argument("kind", choices=["vision", "kb", "slm"]); p.add_argument("version"); p.add_argument("file", nargs="?")
    p.add_argument("--meta"); p.add_argument("--url"); p.add_argument("--sha256"); p.add_argument("--size", type=int)
    p.add_argument("--min-app-version", type=int, default=0)
    args = ap.parse_args()
    if args.cmd == "create-admin":
        create_admin(args.email)
    else:
        publish(args.kind, args.version, args.file, args.meta, args.url, args.sha256, args.size, args.min_app_version)


if __name__ == "__main__":
    main()
