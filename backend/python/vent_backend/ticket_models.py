"""Additive ticket identity mappings; legacy booking constraints remain authoritative."""

from sqlalchemy import (
    CheckConstraint,
    Column,
    DateTime,
    ForeignKey,
    ForeignKeyConstraint,
    Index,
    Integer,
    String,
    UniqueConstraint,
    func,
)

from .shared_schema import UUID, Base, uid


class Ticket(Base):
    __tablename__ = "event_tickets"
    __table_args__ = (
        UniqueConstraint("event_id", "id"),
        UniqueConstraint("event_id", "legacy_user_id"),
        CheckConstraint("status IN ('ACTIVE', 'INACTIVE')"),
        CheckConstraint("source IN ('MANUAL', 'FILE', 'PROVIDER')"),
        CheckConstraint("revision > 0"),
        CheckConstraint("holder_email IS NULL OR holder_email = lower(trim(holder_email))"),
        Index("event_tickets_holder_idx", "holder_email", "status"),
        Index("event_tickets_user_idx", "user_id", "event_id"),
    )
    id = Column(UUID, primary_key=True, default=uid)
    event_id = Column(UUID, ForeignKey("events.id"), nullable=False)
    user_id = Column(UUID, ForeignKey("users.id"))
    legacy_user_id = Column(UUID, ForeignKey("users.id"))
    holder_name = Column(String(120), nullable=False, default="")
    holder_email = Column(String(254))
    phone = Column(String(40))
    ticket_type = Column(String(120), nullable=False, default="General")
    status = Column(String(20), nullable=False, default="ACTIVE")
    inactive_reason = Column(String(120))
    source = Column(String(20), nullable=False)
    revision = Column(Integer, nullable=False, default=1)
    created_at = Column(DateTime(timezone=True), nullable=False, server_default=func.now())
    updated_at = Column(DateTime(timezone=True), nullable=False, server_default=func.now())


class TicketSource(Base):
    __tablename__ = "ticket_sources"
    __table_args__ = (
        ForeignKeyConstraint(["event_id", "ticket_id"], ["event_tickets.event_id", "event_tickets.id"]),
        UniqueConstraint("event_id", "provider", "provider_account", "external_event_id", "external_ticket_id"),
    )
    id = Column(UUID, primary_key=True, default=uid)
    event_id = Column(UUID, nullable=False)
    ticket_id = Column(UUID, nullable=False)
    provider = Column(String(40), nullable=False)
    provider_account = Column(String(254), nullable=False)
    external_event_id = Column(String(254), nullable=False)
    external_ticket_id = Column(String(254), nullable=False)
    order_id = Column(String(254))
    provider_status = Column(String(80))
    purchased_at = Column(DateTime(timezone=True))
    normalized_hash = Column(String(64), nullable=False)
