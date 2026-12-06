"""Persistent staging, jobs and operational state for Neon PostgreSQL."""

from sqlalchemy import Column, DateTime, ForeignKey, Integer, String, Text, UniqueConstraint, func

from .shared_schema import DOCUMENT, UUID, Base, uid


class ImportPreview(Base):
    __tablename__ = "import_previews"
    id = Column(UUID, primary_key=True, default=uid)
    event_id = Column(UUID, ForeignKey("events.id"), nullable=False)
    actor_user_id = Column(UUID, ForeignKey("users.id"), nullable=False)
    kind = Column(String(20), nullable=False)
    revision = Column(Integer, nullable=False, default=1)
    fingerprint = Column(String(64), nullable=False)
    rows = Column(DOCUMENT, nullable=False)
    issues = Column(DOCUMENT, nullable=False)
    result = Column(DOCUMENT)
    expires_at = Column(DateTime(timezone=True), nullable=False)
    created_at = Column(DateTime(timezone=True), nullable=False, server_default=func.now())


class ProviderConnection(Base):
    __tablename__ = "provider_connections"
    __table_args__ = (UniqueConstraint("event_id", "provider", "provider_account", "external_event_id"),)
    id = Column(UUID, primary_key=True, default=uid)
    event_id = Column(UUID, ForeignKey("events.id"), nullable=False)
    provider = Column(String(40), nullable=False)
    provider_account = Column(String(254), nullable=False)
    external_event_id = Column(String(254), nullable=False)
    origin = Column(String(254), nullable=False)
    encrypted_credentials = Column(Text)
    key_version = Column(String(40))
    state = Column(String(40), nullable=False, default="PENDING_CONFIRMATION")
    generation = Column(Integer, nullable=False, default=1)
    last_success_at = Column(DateTime(timezone=True))
    next_poll_at = Column(DateTime(timezone=True))
    created_at = Column(DateTime(timezone=True), nullable=False, server_default=func.now())


class IntegrationJob(Base):
    __tablename__ = "integration_jobs"
    id = Column(UUID, primary_key=True, default=uid)
    event_id = Column(UUID, ForeignKey("events.id"), nullable=False)
    connection_id = Column(UUID, ForeignKey("provider_connections.id"))
    generation = Column(Integer)
    kind = Column(String(40), nullable=False)
    state = Column(String(20), nullable=False, default="QUEUED")
    attempts = Column(Integer, nullable=False, default=0)
    available_at = Column(DateTime(timezone=True), nullable=False, server_default=func.now())
    lease_until = Column(DateTime(timezone=True))
    lease_owner = Column(String(64))
    progress = Column(Integer, nullable=False, default=0)
    payload = Column(DOCUMENT, nullable=False, default=dict)
    result = Column(DOCUMENT)
    error_code = Column(String(80))
    created_at = Column(DateTime(timezone=True), nullable=False, server_default=func.now())


class SyncRun(Base):
    __tablename__ = "sync_runs"
    id = Column(UUID, primary_key=True, default=uid)
    event_id = Column(UUID, ForeignKey("events.id"), nullable=False)
    connection_id = Column(UUID, ForeignKey("provider_connections.id"), nullable=False)
    job_id = Column(UUID, ForeignKey("integration_jobs.id"), nullable=False, unique=True)
    state = Column(String(20), nullable=False)
    counts = Column(DOCUMENT, nullable=False, default=dict)
    error_code = Column(String(80))
    created_at = Column(DateTime(timezone=True), nullable=False, server_default=func.now())
    finished_at = Column(DateTime(timezone=True))


class EventAdmission(Base):
    __tablename__ = "event_admissions"
    ticket_id = Column(UUID, ForeignKey("event_tickets.id"), primary_key=True)
    event_id = Column(UUID, ForeignKey("events.id"), nullable=False)
    staff_user_id = Column(UUID, ForeignKey("users.id"), nullable=False)
    admitted_at = Column(DateTime(timezone=True), nullable=False, server_default=func.now())
    ticket_revision = Column(Integer, nullable=False)


class StaffInvitation(Base):
    __tablename__ = "staff_invitations"
    id = Column(UUID, primary_key=True, default=uid)
    event_id = Column(UUID, ForeignKey("events.id"), nullable=False)
    email = Column(String(254), nullable=False)
    token_hash = Column(String(64), nullable=False, unique=True)
    expires_at = Column(DateTime(timezone=True), nullable=False)
    accepted_at = Column(DateTime(timezone=True))
    revoked_at = Column(DateTime(timezone=True))
    created_by = Column(UUID, ForeignKey("users.id"), nullable=False)


class EventSetup(Base):
    __tablename__ = "event_setup"
    event_id = Column(UUID, ForeignKey("events.id"), primary_key=True)
    timezone = Column(String(80), nullable=False, default="UTC")
    venue = Column(String(300), nullable=False, default="")
    attendee_source = Column(String(20))


class SessionMetadata(Base):
    __tablename__ = "session_metadata"
    session_id = Column(UUID, ForeignKey("sessions.id"), primary_key=True)
    speakers = Column(DOCUMENT, nullable=False, default=list)


class WrappedState(Base):
    __tablename__ = "wrapped_generation"
    event_id = Column(UUID, ForeignKey("events.id"), primary_key=True)
    state = Column(String(20), nullable=False, default="PENDING")
    generated_at = Column(DateTime(timezone=True))
