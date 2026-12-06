"""Separate Neon worker: python -m vent_backend.worker (no web request threads)."""

import secrets
import time
from datetime import datetime, timedelta, timezone

from flask import g
from sqlalchemy import or_, select
from sqlalchemy.orm import sessionmaker

from . import create_app
from .db import Event, ImportPreview, IntegrationJob, ProviderConnection, SyncRun, db
from .provider_http import BevyAdapter, ProviderFailure
from .providers import decrypt_credentials, enqueue
from .shared_schema import instant


def claim(owner):
    now = datetime.now(timezone.utc)
    candidates = db().scalars(select(IntegrationJob).where(
        IntegrationJob.state.in_(["QUEUED", "RETRY", "RUNNING"]), IntegrationJob.available_at <= now,
        or_(IntegrationJob.lease_until.is_(None), IntegrationJob.lease_until <= now),
    ).order_by(IntegrationJob.available_at, IntegrationJob.id).limit(20).with_for_update(skip_locked=True)).all()
    for row in candidates:
        # Event row is also the API mutation lock; skip rather than block other workers.
        event = db().scalar(select(Event).where(Event.id == row.event_id).with_for_update(skip_locked=True))
        if event is None:
            continue
        competing = db().scalar(select(IntegrationJob.id).where(
            IntegrationJob.event_id == row.event_id, IntegrationJob.id != row.id,
            IntegrationJob.state == "RUNNING", IntegrationJob.lease_until > now,
        ).limit(1))
        if competing:
            continue
        # Recover expired event jobs before taking the unique RUNNING slot.
        for expired in db().scalars(select(IntegrationJob).where(
            IntegrationJob.event_id == row.event_id, IntegrationJob.id != row.id,
            IntegrationJob.state == "RUNNING", IntegrationJob.lease_until <= now,
        )):
            expired.state, expired.lease_owner = "RETRY", None
        db().flush()
        row.state, row.lease_owner, row.lease_until = "RUNNING", owner, now + timedelta(seconds=60)
        row.attempts += 1
        db().commit()
        return row.id
    db().commit()
    return None


def heartbeat(job_id, owner):
    # A separate transaction renews the lease without holding a long-running DB lock.
    row = db().scalar(select(IntegrationJob).where(IntegrationJob.id == job_id).with_for_update())
    if not row or row.state != "RUNNING" or row.lease_owner != owner or instant(row.lease_until) <= datetime.now(timezone.utc):
        db().rollback()
        raise ProviderFailure("lease_lost")
    row.lease_until = datetime.now(timezone.utc) + timedelta(seconds=60)
    db().commit()


def process(job_id, owner):
    row = db().get(IntegrationJob, job_id)
    connection = db().get(ProviderConnection, row.connection_id)
    run = db().scalar(select(SyncRun).where(SyncRun.job_id == job_id))
    if not run:
        run = SyncRun(event_id=row.event_id, connection_id=row.connection_id, job_id=row.id, state="RUNNING")
        db().add(run)
    db().commit()
    try:
        if not connection or connection.generation != row.generation or connection.state == "DISCONNECTED":
            raise ProviderFailure("disconnected")
        credentials = decrypt_credentials(connection)
        BevyAdapter().fetch_all(connection, credentials, lambda: heartbeat(job_id, owner))
        # An adapter must return a fully normalized, complete snapshot. Application
        # remains disabled until verified mappings and initial confirmation exist.
        raise ProviderFailure("bevy_live_validation_required")
    except ProviderFailure as failure:
        db().rollback()
        row = db().scalar(select(IntegrationJob).where(IntegrationJob.id == job_id).with_for_update())
        if row.state == "CANCELLED" or row.lease_owner != owner:
            db().rollback()
            return
        run = db().scalar(select(SyncRun).where(SyncRun.job_id == job_id))
        row.error_code = run.error_code = failure.code
        retryable = failure.code in {"rate_limited", "provider_unavailable"} and row.attempts < 5
        row.state = "RETRY" if retryable else "FAILED"
        row.available_at = datetime.now(timezone.utc) + timedelta(seconds=failure.retry_after or min(3600, 30 * 2 ** row.attempts))
        row.lease_until, row.lease_owner, row.payload = None, None, {}
        run.state = row.state
        run.finished_at = datetime.now(timezone.utc)
        if connection and failure.code == "credentials_or_permissions":
            connection.state = "CREDENTIALS_EXPIRED"
        elif connection and failure.code == "event_unavailable":
            connection.state = "ACTION_REQUIRED"
        db().commit()


def maintenance():
    now = datetime.now(timezone.utc)
    for preview in db().scalars(select(ImportPreview).where(ImportPreview.expires_at <= now)):
        preview.rows, preview.issues = [], []
    for connection in db().scalars(select(ProviderConnection).where(
        ProviderConnection.state == "ACTIVE", ProviderConnection.next_poll_at <= now,
    ).with_for_update(skip_locked=True)):
        event = db().get(Event, connection.event_id)
        if instant(event.ends_at) <= now:
            connection.next_poll_at = None
            continue
        enqueue(connection, "SYNC")
        seconds = 600 if instant(event.starts_at) - timedelta(hours=24) <= now else 3600
        connection.next_poll_at = now + timedelta(seconds=seconds)
    db().commit()


def main():
    app = create_app()
    factory = sessionmaker(app.extensions["engine"], expire_on_commit=False)
    owner = secrets.token_hex(24)
    with app.app_context():
        while True:
            g.db = factory()
            try:
                if db().bind.dialect.name != "postgresql":
                    raise RuntimeError("The integration worker requires Neon/PostgreSQL")
                maintenance()
                job_id = claim(owner)
                if job_id:
                    process(job_id, owner)
            except Exception as error:
                db().rollback()
                app.logger.error("Integration worker failed (%s)", type(error).__name__)
            finally:
                db().close()
            time.sleep(2)


if __name__ == "__main__":
    main()
