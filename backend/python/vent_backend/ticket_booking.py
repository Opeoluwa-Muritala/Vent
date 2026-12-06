"""Ticket-based seating; all mutations serialize on the parent event and session."""

import time
from datetime import datetime, timezone

from flask import abort, g
from sqlalchemy import select

from .db import AuditLog, Booking, PointsEntry, Ticket, db, uid
from .shared_schema import instant
from .tickets import lock_event
from .validation import body


def ticket_for_user(event_id, user_id, identifier=None):
    query = select(Ticket).where(Ticket.event_id == event_id, Ticket.user_id == user_id, Ticket.status == "ACTIVE")
    if identifier:
        query = query.where(Ticket.id == identifier)
    rows = db().scalars(query.limit(2)).all()
    if len(rows) != 1:
        abort(409, description="Select one eligible ticket to continue")
    return rows[0]


def preview(row):
    from .events import seats

    lock_event(row.event_id)
    data = body(optional=["ticketIds", "attendeeIds"])
    identifiers = data.get("ticketIds")
    if identifiers is None:
        users = data.get("attendeeIds")
        if not isinstance(users, list) or not 1 <= len(users) <= 500:
            abort(400)
        identifiers = [ticket_for_user(row.event_id, user).id for user in users]
    if not isinstance(identifiers, list) or not 1 <= len(identifiers) <= 500 or any(not isinstance(i, str) for i in identifiers) or len(set(identifiers)) != len(identifiers):
        abort(400)
    tickets = db().scalars(select(Ticket).where(Ticket.event_id == row.event_id, Ticket.id.in_(identifiers), Ticket.status == "ACTIVE")).all()
    if len(tickets) != len(identifiers):
        abort(400, description="Every ticket must be active and belong to this event")
    bookings = db().scalars(select(Booking).where(Booking.session_id == row.id)).all()
    assignments = {booking.ticket_id: booking.seat_id for booking in bookings if booking.ticket_id in identifiers}
    free = [seat for seat in seats(row) if seat["state"] == "FREE" and seat["type"] != "BLOCKED"]
    for identifier in identifiers:
        if identifier not in assignments and free:
            assignments[identifier] = free.pop(0)["id"]
    preview_id = uid()
    db().add(AuditLog(id=preview_id, actor_user_id=g.user.id, event_id=row.event_id, action="TICKET_SEAT_PREVIEW",
                      resource_type="session", resource_id=row.id, payload={
                          "version": row.version, "assignments": assignments, "expires": time.time() + 300,
                          "revisions": {ticket.id: ticket.revision for ticket in tickets},
                      }))
    return {"previewId": preview_id, "baseVersion": row.version, "assignments": assignments,
            "unseated": [identifier for identifier in identifiers if identifier not in assignments]}


def commit(row):
    lock_event(row.event_id)
    data = body(["previewId", "baseVersion"])
    preview = db().get(AuditLog, data["previewId"])
    if not preview or preview.action != "TICKET_SEAT_PREVIEW" or preview.event_id != row.event_id or preview.resource_id != row.id or preview.actor_user_id != g.user.id:
        abort(404)
    if preview.payload["expires"] <= time.time() or preview.payload["version"] != row.version or data["baseVersion"] != row.version:
        abort(409, description="Seating changed; create a fresh preview")
    for identifier, seat_id in preview.payload["assignments"].items():
        ticket = db().get(Ticket, identifier)
        if not ticket or ticket.event_id != row.event_id or ticket.status != "ACTIVE" or ticket.revision != preview.payload["revisions"][identifier]:
            abort(409, description="Ticket changed; create a fresh preview")
        existing = db().scalar(select(Booking).where(Booking.session_id == row.id, Booking.ticket_id == identifier))
        if not existing:
            db().add(Booking(session_id=row.id, ticket_id=identifier, user_id=ticket.user_id, seat_id=seat_id))
    row.version += 1
    preview.action = "TICKET_SEAT_PREVIEW_COMMITTED"
    return "", 204


def record_checkin(row, ticket):
    from .events import session_phase

    lock_event(row.event_id)
    now = datetime.now(timezone.utc)
    if ticket.status != "ACTIVE" or ticket.event_id != row.event_id:
        abort(409, description="Ticket is not eligible")
    if session_phase(row) == "ENDED" or not instant(row.checkin_opens_at) <= now <= instant(row.checkin_closes_at):
        abort(409, description="Check-in is closed")
    booking = db().scalar(select(Booking).where(Booking.session_id == row.id, Booking.ticket_id == ticket.id).with_for_update())
    if not booking:
        abort(409, description="A seat assignment is required")
    first = booking.checked_in_at is None
    booking.checked_in_at = booking.checked_in_at or now
    user_id = ticket.user_id
    points = 0
    if first and user_id:
        existing = db().scalar(select(PointsEntry.id).where(
            PointsEntry.event_id == row.event_id, PointsEntry.user_id == user_id,
            PointsEntry.source == "SESSION_CHECKIN", PointsEntry.source_id == row.id,
        ))
        if not existing:
            db().add(PointsEntry(user_id=user_id, event_id=row.event_id, source="SESSION_CHECKIN", source_id=row.id, amount=10))
            points = 10
    row.version += int(first)
    label = next(seat["label"] for seat in row.hall.payload["seats"] if seat["id"] == booking.seat_id)
    return {"status": "checked_in", "seatLabel": label, "pointsAwarded": points}
