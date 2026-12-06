"""Shared holder/status lifecycle for manual, file and provider mutations."""

from datetime import datetime, timezone

from flask import g
from sqlalchemy import select

from .db import AuditLog, Booking, Membership, Session, Ticket, db


def revoke_unused_membership(event_id, user_id):
    if not user_id:
        return
    db().flush()
    if not db().scalar(select(Ticket.id).where(
        Ticket.event_id == event_id, Ticket.user_id == user_id, Ticket.status == "ACTIVE",
    ).limit(1)):
        member = db().get(Membership, (event_id, user_id))
        if member and member.role == "ATTENDEE":
            db().delete(member)


def update_ticket(ticket, value):
    previous_user = ticket.user_id
    holder_changed = ticket.holder_email != value["holderEmail"] or ticket.holder_name != value["holderName"]
    if holder_changed:
        ticket.user_id = None
    ticket.holder_name, ticket.holder_email = value["holderName"], value["holderEmail"]
    ticket.phone, ticket.ticket_type = value.get("phone"), value.get("ticketType", "General")
    ticket.status = value["status"]
    ticket.inactive_reason = value.get("providerStatus", "inactive") if ticket.status == "INACTIVE" else None
    ticket.revision += 1
    ticket.updated_at = datetime.now(timezone.utc)
    # Preserve check-in history, including bookings for sessions already underway.
    if ticket.status == "INACTIVE" or holder_changed:
        bookings = db().scalars(select(Booking).join(Session, Booking.session_id == Session.id).where(
            Booking.ticket_id == ticket.id, Booking.checked_in_at.is_(None), Session.starts_at > ticket.updated_at,
        )).all()
        for booking in bookings:
            session = db().get(Session, booking.session_id)
            session.version += 1
            db().delete(booking)
    revoke_unused_membership(ticket.event_id, previous_user)
    db().add(AuditLog(actor_user_id=getattr(getattr(g, "user", None), "id", None), event_id=ticket.event_id,
                      action="TICKET_UPDATED", resource_type="ticket", resource_id=ticket.id,
                      payload={"revision": ticket.revision, "status": ticket.status, "holderChanged": holder_changed}))
