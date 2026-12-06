"""Ticket services and organizer-only management during the identity transition."""

from datetime import datetime, timezone

from flask import Blueprint, abort, current_app, g, request
from sqlalchemy import select

from .auth import protected
from .db import AuditLog, Event, Membership, Ticket, db, uid
from .shared_schema import iso
from .validation import body, email, text

tickets = Blueprint("tickets", __name__)


def enabled():
    return current_app.config["TICKET_IDENTITY_ENABLED"]


@tickets.before_request
def require_capability():
    if not enabled():
        abort(404)


def lock_event(event_id):
    row = db().scalar(select(Event).where(Event.id == event_id).with_for_update())
    if row is None:
        abort(404)
    return row


def organizer_event(event_id):
    member = db().get(Membership, (event_id, g.user.id))
    if not member or member.role != "ORGANIZER":
        abort(404)
    return lock_event(event_id)


def dto(row):
    return dict(
        id=row.id, eventId=row.event_id, userId=row.user_id,
        holderName=row.holder_name, holderEmail=row.holder_email, phone=row.phone,
        ticketType=row.ticket_type, status=row.status, inactiveReason=row.inactive_reason,
        source=row.source, revision=row.revision, needsEmail=row.holder_email is None,
        createdAt=iso(row.created_at), updatedAt=iso(row.updated_at),
    )


def active_for_email(address):
    return select(Ticket).where(Ticket.holder_email == address, Ticket.status == "ACTIVE")


def has_invitation(address):
    if not enabled():
        return False
    from .db import StaffInvitation

    return db().scalar(active_for_email(address).limit(1)) is not None or db().scalar(select(StaffInvitation.id).where(
        StaffInvitation.email == address, StaffInvitation.accepted_at.is_(None), StaffInvitation.revoked_at.is_(None),
        StaffInvitation.expires_at > datetime.now(timezone.utc),
    ).limit(1)) is not None


def link_verified_holder(user):
    """Only call after verifying this email, never during import or assignment."""
    if not enabled():
        return
    rows = db().scalars(active_for_email(user.email.strip().lower()).with_for_update()).all()
    for row in rows:
        row.user_id = user.id
        from .db import Booking

        for booking in db().scalars(select(Booking).where(Booking.ticket_id == row.id, Booking.checked_in_at.is_(None))):
            booking.user_id = user.id
        # Keep staff and organizer roles intact; a ticket cannot elevate privileges.
        if not db().get(Membership, (row.event_id, user.id)):
            db().add(Membership(event_id=row.event_id, user_id=user.id, role="ATTENDEE"))
            db().flush()


@tickets.get("/me/tickets")
@protected
def own_tickets():
    return [dto(row) for row in db().scalars(
        select(Ticket).where(Ticket.user_id == g.user.id).order_by(Ticket.created_at, Ticket.id)
    )]


@tickets.route("/events/<event_id>/tickets", methods=["GET", "POST"])
@protected
def event_tickets(event_id):
    organizer_event(event_id)
    if request.method == "GET":
        return [dto(row) for row in db().scalars(
            select(Ticket).where(Ticket.event_id == event_id).order_by(Ticket.created_at, Ticket.id)
        )]
    data = body(["holderName"], ["holderEmail", "phone", "ticketType"])
    row = Ticket(
        event_id=event_id, holder_name=text(data["holderName"], 120, 0),
        holder_email=email(data["holderEmail"]) if data.get("holderEmail") else None,
        phone=text(data["phone"], 40) if data.get("phone") else None,
        ticket_type=text(data.get("ticketType", "General"), 120), source="MANUAL",
    )
    db().add(row)
    db().flush()
    db().add(AuditLog(actor_user_id=g.user.id, event_id=event_id, action="TICKET_CREATED",
                      resource_type="ticket", resource_id=row.id, payload={"revision": row.revision}))
    return dto(row), 201


@tickets.get("/events/<event_id>/tickets/<identifier>")
@protected
def ticket_detail(event_id, identifier):
    organizer_event(event_id)
    row = db().get(Ticket, identifier)
    if not row or row.event_id != event_id:
        abort(404)
    return dto(row)


@tickets.put("/events/<event_id>/tickets/<identifier>/holder")
@protected
def assign_holder(event_id, identifier):
    organizer_event(event_id)
    row = db().scalar(select(Ticket).where(Ticket.id == identifier, Ticket.event_id == event_id).with_for_update())
    if row is None:
        abort(404)
    data = body(["holderName", "holderEmail", "revision"])
    if type(data["revision"]) is not int or data["revision"] != row.revision:
        abort(409, description="Ticket changed; reload before assigning its holder")
    name = text(data["holderName"], 120, 0)
    address = email(data["holderEmail"]) if data["holderEmail"] is not None else None
    if (row.holder_name, row.holder_email) == (name, address):
        return dto(row)
    old_user = row.user_id
    row.holder_name, row.holder_email, row.user_id = name, address, None
    row.revision += 1
    row.updated_at = datetime.now(timezone.utc)
    db().flush()
    if old_user and not db().scalar(select(Ticket.id).where(
        Ticket.event_id == event_id, Ticket.user_id == old_user, Ticket.status == "ACTIVE"
    ).limit(1)):
        member = db().get(Membership, (event_id, old_user))
        if member and member.role == "ATTENDEE":
            db().delete(member)
    db().add(AuditLog(id=uid(), actor_user_id=g.user.id, event_id=event_id, action="TICKET_HOLDER_ASSIGNED",
                      resource_type="ticket", resource_id=row.id,
                      payload={"revision": row.revision, "previousUserId": old_user}))
    return dto(row)
