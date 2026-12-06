"""Provider registry, versioned credential encryption and guarded connections.

Bevy remains deliberately unavailable until real account access and field mappings
have been verified. No guessed provider fields are used to mutate tickets.
"""

import base64
import json
import os
import secrets
from datetime import datetime, timezone

from flask import Blueprint, abort, current_app
from sqlalchemy import select

from .auth import protected
from .db import ImportPreview, IntegrationJob, ProviderConnection, SyncRun, db
from .shared_schema import iso
from .tickets import enabled, organizer_event

providers = Blueprint("providers", __name__)
REGISTRY = [
    {"id": "bevy", "name": "Bevy", "connectable": False,
     "reason": "Live account validation and attendee field mappings are pending. Import a file to continue.",
     "fields": [{"id": "origin", "type": "URL", "label": "Approved community URL", "required": True},
                {"id": "externalEventId", "type": "TEXT", "label": "Event ID", "required": True},
                {"id": "apiKey", "type": "SECRET", "label": "HQ Administrator API key", "required": True}]},
    *[{"id": identifier, "name": name, "connectable": False, "fields": [],
       "reason": "Import a CSV or XLSX export from this provider."}
      for identifier, name in [("tix-africa", "Tix Africa"), ("jetron", "Jetron"), ("eventify", "Eventify"),
                               ("shows-ng", "Shows.NG"), ("eventbrite", "Eventbrite"), ("luma", "Luma"), ("other", "Other")]],
]


def credential_keys():
    # Version => base64 32-byte key; no fallback to JWT/Flask secrets.
    raw = current_app.config.get("PROVIDER_CREDENTIAL_KEYS") or os.getenv("PROVIDER_CREDENTIAL_KEYS", "{}")
    try:
        mapping = json.loads(raw) if isinstance(raw, str) else raw
        return {version: base64.b64decode(key, validate=True) for version, key in mapping.items()}
    except (ValueError, TypeError, AttributeError):
        abort(503, description="Provider credential encryption is not configured")


def encrypt_credentials(value, event_id, connection_id):
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM

    version = current_app.config.get("PROVIDER_CREDENTIAL_KEY_VERSION") or os.getenv("PROVIDER_CREDENTIAL_KEY_VERSION")
    key = credential_keys().get(version)
    if not key or len(key) != 32:
        abort(503, description="Provider credential encryption is not configured")
    nonce = secrets.token_bytes(12)
    aad = f"vent-provider:{event_id}:{connection_id}:{version}".encode()
    encrypted = AESGCM(key).encrypt(nonce, json.dumps(value).encode(), aad)
    return version, base64.b64encode(nonce + encrypted).decode()


def decrypt_credentials(connection):
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM

    key = credential_keys().get(connection.key_version)
    if not key or len(key) != 32 or not connection.encrypted_credentials:
        raise ValueError("credentials_unavailable")
    raw = base64.b64decode(connection.encrypted_credentials, validate=True)
    aad = f"vent-provider:{connection.event_id}:{connection.id}:{connection.key_version}".encode()
    return json.loads(AESGCM(key).decrypt(raw[:12], raw[12:], aad))


def connection_dto(row):
    return dict(id=row.id, eventId=row.event_id, provider=row.provider, state=row.state,
                externalEventId=row.external_event_id, origin=row.origin,
                lastSuccessAt=iso(row.last_success_at) if row.last_success_at else None,
                nextPollAt=iso(row.next_poll_at) if row.next_poll_at else None)


def connection_for(event_id, identifier):
    organizer_event(event_id)
    row = db().get(ProviderConnection, identifier)
    if not row or row.event_id != event_id:
        abort(404)
    return row


def enqueue(connection, kind):
    existing = db().scalar(select(IntegrationJob).where(
        IntegrationJob.connection_id == connection.id, IntegrationJob.state.in_(["QUEUED", "RUNNING", "RETRY"]),
    ).limit(1))
    if existing:
        return existing
    job = IntegrationJob(event_id=connection.event_id, connection_id=connection.id,
                         generation=connection.generation, kind=kind)
    db().add(job)
    db().flush()
    return job


@providers.get("/providers")
@protected
def provider_registry():
    return REGISTRY


@providers.before_request
def capability():
    if not enabled():
        abort(404)


@providers.route("/events/<event_id>/connections", methods=["GET", "POST"])
@protected
def connections(event_id):
    from flask import request

    organizer_event(event_id)
    if request.method == "GET":
        return [connection_dto(row) for row in db().scalars(select(ProviderConnection).where(ProviderConnection.event_id == event_id))]
    # Until the adapter passes a live test, do not accept or retain credentials.
    abort(503, description="Bevy connection validation is pending. Import a CSV or XLSX export to continue.")


@providers.post("/events/<event_id>/connections/<identifier>/sync")
@protected
def sync_connection(event_id, identifier):
    row = connection_for(event_id, identifier)
    if row.state != "ACTIVE" or not row.encrypted_credentials:
        abort(409, description="Reconnect and confirm this provider before syncing")
    job = enqueue(row, "SYNC")
    return {"jobId": job.id, "state": job.state}, 202


@providers.post("/events/<event_id>/connections/<identifier>/preview")
@protected
def preview_connection(event_id, identifier):
    row = connection_for(event_id, identifier)
    if row.state != "PENDING_CONFIRMATION":
        abort(409)
    job = enqueue(row, "INITIAL_PREVIEW")
    return {"jobId": job.id, "state": job.state}, 202


@providers.post("/events/<event_id>/connections/<identifier>/disconnect")
@protected
def disconnect_connection(event_id, identifier):
    row = connection_for(event_id, identifier)
    row.encrypted_credentials, row.key_version, row.next_poll_at = None, None, None
    row.state = "DISCONNECTED"
    row.generation += 1
    for job in db().scalars(select(IntegrationJob).where(
        IntegrationJob.connection_id == identifier, IntegrationJob.state.in_(["QUEUED", "RUNNING", "RETRY"]),
    )):
        job.state = "CANCELLED"
        job.payload = {}
    for preview in db().scalars(select(ImportPreview).where(ImportPreview.event_id == event_id, ImportPreview.kind == "provider")):
        preview.rows, preview.issues = [], []
        preview.expires_at = datetime.now(timezone.utc)
    return connection_dto(row)


@providers.post("/events/<event_id>/connections/<identifier>/reconnect")
@protected
def reconnect_connection(event_id, identifier):
    connection_for(event_id, identifier)
    abort(503, description="Bevy live validation is pending; use file import")


@providers.get("/events/<event_id>/jobs/<identifier>")
@protected
def job_status(event_id, identifier):
    organizer_event(event_id)
    row = db().get(IntegrationJob, identifier)
    if not row or row.event_id != event_id:
        abort(404)
    return dict(id=row.id, state=row.state, progress=row.progress, attempts=row.attempts,
                result=row.result, errorCode=row.error_code)


@providers.get("/events/<event_id>/sync-runs")
@protected
def sync_history(event_id):
    from flask import request

    organizer_event(event_id)
    try:
        offset = int(request.args.get("offset", 0))
        if not 0 <= offset <= 100_000:
            raise ValueError()
    except ValueError:
        abort(400)
    return [dict(id=row.id, connectionId=row.connection_id, state=row.state, counts=row.counts,
                 errorCode=row.error_code, createdAt=iso(row.created_at),
                 finishedAt=iso(row.finished_at) if row.finished_at else None)
            for row in db().scalars(select(SyncRun).where(SyncRun.event_id == event_id)
                                   .order_by(SyncRun.created_at.desc(), SyncRun.id).offset(offset).limit(50))]
