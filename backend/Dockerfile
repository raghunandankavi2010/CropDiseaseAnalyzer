FROM python:3.12-slim
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
WORKDIR /srv
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY . .
# The folder must exist (owned by app) before a volume mounts there, or Docker creates it root-owned.
RUN useradd -m app && mkdir -p /srv/data/files && chown -R app /srv/data
USER app
EXPOSE 8000
# Migrate, create the first admin if asked to, then serve. PORT is set by most hosts (Render, Koyeb).
CMD alembic upgrade head && python -m app.bootstrap && uvicorn app.main:app --host 0.0.0.0 --port ${PORT:-8000} --proxy-headers --forwarded-allow-ips='*'
