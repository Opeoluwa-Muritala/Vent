"""Ticket-specific online admission and restricted staff invitations/search."""

import hashlib
import secrets
from datetime import datetime, timedelta, timezone

import jwt
from flask import Blueprint, abort, current_app, g, request
from sqlalchemy import func, or_, select

from .auth import protected, signed, token_context
from .db import Event, EventAdmission, Membership, StaffInvitation, Ticket, db
from .shared_schema import instant, iso
from .tickets import enabled, lock_event, organizer_event
from .validation import body, email, text

admission = Blueprint("admission", __name__)


@admission.before_request
def capability():
    if not enabled():
        abort(404)


def staff_event(event_id):
    member = db().get(Membership, (event_id, g.user.id))
    if not member or member.role not in {"ORGANIZER", "STAFF"}:
        abort(404)
    return lock_event(event_id)


def selected_ticket(event_id, ticket_id=None):
    query = select(Ticket).where(Ticket.event_id == event_id, Ticket.user_id == g.user.id, Ticket.status == "ACTIVE")
    if ticket_id:
        query = query.where(Ticket.id == ticket_id)
    rows = db().scalars(query.limit(2)).all()
    if not rows:
        abort(404)
    if len(rows) > 1:
        return None
    return rows[0]


def issue_pass(ticket):
    event = db().get(Event, ticket.event_id)
    expires = datetime.now(timezone.utc) + timedelta(minutes=5)
    return dict(token=signed({"sub": g.user.id, "event": event.id, "ticket": ticket.id,
                              "revision": ticket.revision}, "pass", 300),
                expiresAt=iso(expires), attendeeName=ticket.holder_name, ticketType=ticket.ticket_type,
                eventTitle=event.title, ticketId=ticket.id, revision=ticket.revision)


@admission.get("/events/<event_id>/tickets/<identifier>/pass")
@protected
def ticket_pass(event_id, identifier):
    lock_event(event_id)
    ticket = selected_ticket(event_id, identifier)
    return issue_pass(ticket)


def outcome(event_id, token, admit=False):
    issuer, audience = token_context("pass")
    try:
        claims = jwt.decode(token, current_app.config["SECRET_KEY"], algorithms=["HS256"],
                            issuer=issuer, audience=audience,
                            options={"require": ["exp", "iat", "sub", "jti", "ticket", "revision", "event"]})
    except jwt.ExpiredSignatureError:
        return {"status": "EXPIRED", "message": "Pass expired; ask the holder to refresh online"}
    except jwt.InvalidTokenError:
        return {"status": "INVALID", "message": "This pass could not be validated"}
    if claims.get("purpose") != "admission":
        return {"status": "INVALID", "message": "This pass could not be validated"}
    if claims.get("event") != event_id:
        return {"status": "WRONG_EVENT", "message": "This pass belongs to another event"}
    try:
        import uuid

        identifier = str(uuid.UUID(claims["ticket"]))
    except (ValueError, TypeError, AttributeError):
        return {"status": "INVALID", "message": "Invalid ticket"}
    ticket = db().scalar(select(Ticket).where(Ticket.id == identifier, Ticket.event_id == event_id).with_for_update())
    if not ticket:
        return {"status": "INVALID", "message": "Invalid ticket"}
    if ticket.status != "ACTIVE":
        return {"status": "INACTIVE", "message": "Ticket is inactive or refunded"}
    if claims["revision"] != ticket.revision or claims["sub"] != ticket.user_id:
        return {"status": "INVALID", "message": "Pass changed; ask the holder to refresh"}
    original = db().get(EventAdmission, ticket.id)
    if original:
        return dict(status="ALREADY_ADMITTED", message="Already admitted", admittedAt=iso(original.admitted_at),
                    holderName=ticket.holder_name, ticketType=ticket.ticket_type)
    now = datetime.now(timezone.utc)
    if admit:
        db().add(EventAdmission(ticket_id=ticket.id, event_id=event_id, staff_user_id=g.user.id,
                                admitted_at=now, ticket_revision=ticket.revision))
    return dict(status="ADMITTED" if admit else "VALID", message="Admitted" if admit else "Valid ticket",
                holderName=ticket.holder_name, ticketType=ticket.ticket_type,
                admittedAt=iso(now) if admit else None)


@admission.post("/events/<event_id>/admission/validate")
@protected
def validate_admission(event_id):
    staff_event(event_id)
    return outcome(event_id, text(body(["token"])["token"], 4096))


@admission.post("/events/<event_id>/admission/admit")
@protected
def admit_ticket(event_id):
    staff_event(event_id)
    return outcome(event_id, text(body(["token"])["token"], 4096), True)


@admission.get("/events/<event_id>/admission/search")
@protected
def search_tickets(event_id):
    staff_event(event_id)
    query = text(request.args.get("q", ""), 120, 2).lower()
    # Literal substring matching: wildcard characters never expand the search.
    escaped = query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
    rows = db().scalars(select(Ticket).where(Ticket.event_id == event_id, or_(
        func.lower(Ticket.holder_name).like("%" + escaped + "%", escape="\\"),
        Ticket.holder_email.like("%" + escaped + "%", escape="\\"),
    )).order_by(Ticket.holder_name, Ticket.id).limit(30))
    return [dict(id=row.id, holderName=row.holder_name, ticketType=row.ticket_type, status=row.status,
                 admittedAt=iso(record.admitted_at) if (record := db().get(EventAdmission, row.id)) else None)
            for row in rows]


@admission.post("/events/<event_id>/staff-invitations")
@protected
def invite_staff(event_id):
    organizer_event(event_id)
    address = email(body(["email"])["email"])
    raw = secrets.token_urlsafe(32)
    row = StaffInvitation(event_id=event_id, email=address, token_hash=hashlib.sha256(raw.encode()).hexdigest(),
                           expires_at=datetime.now(timezone.utc) + timedelta(days=7), created_by=g.user.id)
    db().add(row)
    db().flush()
    # Shown once to the organizer; no automatic external messaging.
    # Acceptance is linked to the verified email; invitation credentials never
    # need to be returned to or entered on a client.
    return dict(id=row.id, email=address, expiresAt=iso(row.expires_at)), 201


@admission.delete("/events/<event_id>/staff-invitations/<identifier>")
@protected
def revoke_invite(event_id, identifier):
    organizer_event(event_id)
    row = db().get(StaffInvitation, identifier)
    if not row or row.event_id != event_id:
        abort(404)
    row.revoked_at = datetime.now(timezone.utc)
    return "", 204


@admission.post("/staff-invitations/accept")
@protected
def accept_invite():
    token = text(body(["token"])["token"], 128, 32)
    row = db().scalar(select(StaffInvitation).where(
        StaffInvitation.token_hash == hashlib.sha256(token.encode()).hexdigest(),
    ).with_for_update())
    now = datetime.now(timezone.utc)
    if not row or row.email != g.user.email.lower() or row.accepted_at or row.revoked_at or instant(row.expires_at) <= now:
        abort(404, description="Invitation unavailable or expired")
    lock_event(row.event_id)
    member = db().get(Membership, (row.event_id, g.user.id))
    if member and member.role != "STAFF":
        abort(409, description="This account already holds another event role")
    if not member:
        db().add(Membership(event_id=row.event_id, user_id=g.user.id, role="STAFF"))
    row.accepted_at = now
    return {"eventId": row.event_id, "role": "STAFF"}
