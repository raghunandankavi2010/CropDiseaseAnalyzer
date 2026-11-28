"""CropTriage backend: the phone API (/v1), the expert portal (/portal) and public artifact downloads (/files)."""
from fastapi import FastAPI, HTTPException, Request
from fastapi.responses import RedirectResponse
from starlette.middleware.sessions import SessionMiddleware
from .config import settings
from .routes import api, portal
from .storage import serve

app = FastAPI(title="CropTriage", version="1.0.0")
app.add_middleware(
    SessionMiddleware, secret_key=settings.secret_key, session_cookie="ct_session",
    same_site="lax", https_only=settings.secure_cookies, max_age=12 * 3600,
)
app.include_router(api.router)
app.include_router(portal.router)


@app.get("/files/artifacts/{path:path}")
def artifact_file(path: str):
    """Models and knowledge bases are public (no secrets in them). On disk storage, Range requests let phones resume."""
    try:
        return serve(f"artifacts/{path}", "application/octet-stream", "public, max-age=86400")
    except FileNotFoundError:
        raise HTTPException(404, "not found")


@app.exception_handler(portal.LoginRequired)
def _login(request: Request, exc: portal.LoginRequired):
    return RedirectResponse("/portal/login", status_code=303)


@app.get("/health")
def health():
    return {"ok": True}


@app.get("/")
def root():
    return RedirectResponse("/portal")
