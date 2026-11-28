"""Runs before the server starts: create the first admin from ADMIN_EMAIL / ADMIN_PASSWORD if there is none.

Free hosting tiers often have no shell, so this is how the first reviewer gets in. Remove the two
variables once the admin exists; changing them later does nothing.
"""
import os
from sqlalchemy import select
from .db import SessionLocal
from .models import Reviewer
from .security import hash_password


def main() -> None:
    email, password = os.getenv("ADMIN_EMAIL", "").strip().lower(), os.getenv("ADMIN_PASSWORD", "")
    if not email or len(password) < 10:
        return
    with SessionLocal() as db:
        if db.scalar(select(Reviewer).where(Reviewer.is_admin.is_(True)).limit(1)):
            return
        db.add(Reviewer(email=email, password_hash=hash_password(password), is_admin=True))
        db.commit()
    print(f"bootstrap: created admin {email}")


if __name__ == "__main__":
    main()
