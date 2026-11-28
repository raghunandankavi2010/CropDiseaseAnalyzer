from alembic import context
from app.config import settings
from app.db import Base, make_engine
from app import models  # noqa: F401  (registers the tables)

target_metadata = Base.metadata


def run() -> None:
    if context.is_offline_mode():
        context.configure(url=settings.database_url, target_metadata=target_metadata, literal_binds=True)
        with context.begin_transaction():
            context.run_migrations()
        return
    with make_engine(settings.database_url).connect() as conn:
        context.configure(connection=conn, target_metadata=target_metadata)
        with context.begin_transaction():
            context.run_migrations()


run()
