import re
import time
import uuid
from datetime import datetime, timedelta, timezone

from flask import Blueprint, abort, g, request
from sqlalchemy import func, select

from .auth import can_create_events, decode, protected, signed
from .checkin_codes import issue as issue_checkin_code
from .checkin_codes import verify as verify_checkin_code
from .db import (
    Answer,
    AuditLog,
    Award,
    Badge,
    Booking,
    Event,
    Hall,
    Membership,
    PointsEntry,
    Poll,
    Quest,
    Session,
    User,
    canonical_id,
    db,
    uid,
)
from .tickets import enabled as ticket_identity_enabled
from .validation import body, email, number, text, timestamp

api = Blueprint("events", __name__)


def get(model, identifier, lock=False):
    query = select(model).where(model.id == identifier)
    row = db().scalar(query.with_for_update() if lock else query)
    if row is None:
        abort(404)
    return row


def access(event_id, roles=None):
    member = db().get(Membership, (event_id, g.user.id))
    if not member:
        abort(404)
    if roles is None and member.role == "STAFF":
        abort(403)
    if roles and member.role not in roles:
        abort(403)
    return member


def session(identifier, roles=None, lock=False):
    row = get(Session, identifier)
    access(row.event_id, roles)
    if lock and ticket_identity_enabled():
        from .tickets import lock_event

        lock_event(row.event_id)
    if lock:
        row = get(Session, identifier, True)
    return row


def color(value):
    value = text(value, 8, 8)
    if not re.fullmatch("[0-9a-fA-F]{8}", value):
        abort(400, description="seedArgb must be eight hexadecimal digits")
    return value.upper()


def schedule(data, checkin=False):
    start, end = timestamp(data["startsAt"]), timestamp(data["endsAt"])
    if end <= start:
        abort(400, description="endsAt must follow startsAt")
    if checkin and timestamp(data["checkInClosesAt"]) <= timestamp(data["checkInOpensAt"]):
        abort(400, description="Invalid check-in window")
    if checkin and ticket_identity_enabled():
        from .setup import valid_window

        if not valid_window(start, end, timestamp(data["checkInOpensAt"]), timestamp(data["checkInClosesAt"])):
            abort(400, description="Check-in must open before start and close before end")
    return dict(data, title=text(data["title"]))


def event_dto(event):
    sessions = db().scalars(select(Session).where(Session.event_id == event.id)).all()
    member = db().get(Membership, (event.id, g.user.id))
    return dict(
        event.payload,
        id=event.id,
        sessions=[dict(s.payload, phase=session_phase(s),
                       speaker=latest_metadata(event.id, "SESSION_DETAILS", s.id).get("speaker", "")) for s in sessions],
        role=member.role if member else None,
        published=event.published,
    )


def latest_metadata(event_id, action, resource_id):
    row = db().scalar(select(AuditLog).where(
        AuditLog.event_id == event_id, AuditLog.action == action, AuditLog.resource_id == resource_id
    ).order_by(AuditLog.created_at.desc(), AuditLog.id.desc()))
    return row.payload if row else {}


def session_phase(row):
    return latest_metadata(row.event_id, "SESSION_PHASE", row.id).get("phase", "UPCOMING")


def audit(event_id, action, resource_id, payload):
    db().add(AuditLog(id=uid(), actor_user_id=g.user.id, event_id=event_id, action=action,
                      resource_type="operation", resource_id=resource_id, payload=payload,
                      created_at=datetime.now(timezone.utc)))


@api.post("/sessions/<identifier>/phase")
@protected
def set_session_phase(identifier):
    row = session(identifier, ["ORGANIZER"], True)
    get(Event, row.event_id, True)
    phase = text(body(["phase"])["phase"], 20)
    if phase not in ("UPCOMING", "LIVE", "ENDED"):
        abort(400)
    if phase == "LIVE":
        for other in db().scalars(select(Session).where(Session.event_id == row.event_id, Session.id != row.id)):
            if session_phase(other) == "LIVE":
                audit(row.event_id, "SESSION_PHASE", other.id, {"phase": "ENDED"})
    audit(row.event_id, "SESSION_PHASE", row.id, {"phase": phase})
    return dict(row.payload, phase=phase)


@api.get("/events/<identifier>/halls")
@protected
def halls(identifier):
    access(identifier)
    return [dict(h.payload, id=h.id) for h in db().scalars(select(Hall).where(Hall.event_id == identifier))]


@api.get("/sessions/<identifier>/attendees")
@protected
def session_attendees(identifier):
    row = session(identifier, ["ORGANIZER", "STAFF"])
    labels = {s["id"]: s["label"] for s in row.hall.payload["seats"]}
    return [{"attendeeId": b.ticket_id if ticket_identity_enabled() else b.user_id, "seatLabel": labels.get(b.seat_id, ""), "checkedIn": bool(b.checked_in)}
            for b in db().scalars(select(Booking).where(Booking.session_id == identifier))]


@api.post("/sessions/<identifier>/checkin/staff")
@protected
def staff_checkin(identifier):
    row = session(identifier, ["ORGANIZER", "STAFF"], True)
    data = body(optional=["token", "attendeeId"])
    if ticket_identity_enabled():
        from .admission import outcome
        from .db import Ticket
        from .ticket_booking import record_checkin as ticket_checkin

        if bool(data.get("token")) == bool(data.get("attendeeId")):
            abort(400)
        if data.get("token"):
            result = outcome(row.event_id, text(data["token"], 4096))
            if result["status"] not in {"VALID", "ALREADY_ADMITTED"}:
                return dict(code="invalid_pass", message=result["message"], admission=result), 409
            claims = decode(data["token"], "pass")
            ticket = db().get(Ticket, claims["ticket"])
        else:
            ticket = db().get(Ticket, text(data["attendeeId"], 36))
        if not ticket or ticket.event_id != row.event_id:
            abort(404)
        return ticket_checkin(row, ticket)
    if bool(data.get("token")) == bool(data.get("attendeeId")):
        abort(400)
    if data.get("token"):
        claims = decode(text(data["token"], 4096), "pass")
        if claims.get("event") != row.event_id:
            abort(400)
        user_id = claims.get("sub")
    else:
        user_id = text(data["attendeeId"], 36)
    try:
        user_id = str(uuid.UUID(user_id))
    except (ValueError, TypeError, AttributeError):
        abort(400)
    member = db().get(Membership, (row.event_id, user_id))
    if not member or member.role != "ATTENDEE":
        abort(404)
    result = record_checkin(row, user_id)
    audit(row.event_id, "STAFF_CHECKIN", row.id, {"attendeeId": user_id})
    return result


@api.post("/halls/<identifier>/draft")
@protected
def save_layout_draft(identifier):
    hall = get(Hall, identifier, True)
    access(hall.event_id, ["ORGANIZER"])
    value = layout(body(["width", "height", "seats", "elements"]))
    audit(hall.event_id, "HALL_DRAFT", hall.id, value)
    audit(hall.event_id, "HALL_STATUS", hall.id, {"published": False})
    return "", 204


@api.get("/halls/<identifier>/draft")
@protected
def layout_draft(identifier):
    hall = get(Hall, identifier)
    access(hall.event_id, ["ORGANIZER"])
    return dict(latest_metadata(hall.event_id, "HALL_DRAFT", hall.id) or hall.payload, id=hall.id, name=hall.name,
                layoutPublished=latest_metadata(hall.event_id, "HALL_STATUS", hall.id).get("published", False))


@api.get("/events/<identifier>/membership")
@protected
def membership(identifier):
    member = access(identifier, ["ORGANIZER", "ATTENDEE", "STAFF"])
    return {"eventId": identifier, "role": member.role}


@api.get("/events")
@protected
def events():
    rows = db().scalars(select(Event).join(Membership).where(Membership.user_id == g.user.id)).all()
    return [event_dto(e) for e in rows]


@api.get("/events/<identifier>")
@protected
def event_detail(identifier):
    access(identifier)
    return event_dto(get(Event, identifier))


@api.post("/events")
@protected
def create_event():
    if not can_create_events(g.user):
        abort(403, description="Complete organizer signup before creating an event")
    data = schedule(body(["title", "startsAt", "endsAt", "seedArgb"], ["coverImageUrl", "requestId"]))
    request_id = data.pop("requestId", None)
    try:
        identifier = str(uuid.UUID(request_id)) if request_id is not None else uid()
    except (ValueError, TypeError, AttributeError):
        abort(400, description="requestId must be a UUID")
    data["seedArgb"] = color(data["seedArgb"])
    # Cover uploads belong to a separate storage service; never fetch supplied URLs.
    if data.get("coverImageUrl") is not None:
        from urllib.parse import urlsplit

        cover = urlsplit(text(data["coverImageUrl"], 2048))
        if cover.scheme != "https" or not cover.hostname or cover.username:
            abort(400)
    else:
        data.pop("coverImageUrl", None)
    # Serialize creates per account, including rate checks and idempotent retries.
    db().scalar(select(User).where(User.id == g.user.id).with_for_update())
    previous = db().get(Event, identifier)
    if previous:
        member = db().get(Membership, (identifier, g.user.id))
        same = (
            previous.title == data["title"]
            and previous.seed_argb == int(data["seedArgb"], 16)
            and timestamp(previous.payload["startsAt"]) == timestamp(data["startsAt"])
            and timestamp(previous.payload["endsAt"]) == timestamp(data["endsAt"])
            and previous.cover_image_url == data.get("coverImageUrl")
        )
        if not member or member.role != "ORGANIZER" or not same:
            abort(409, description="That creation request was already used")
        return event_dto(previous), 200
    recent = db().scalar(
        select(func.count())
        .select_from(AuditLog)
        .where(
            AuditLog.actor_user_id == g.user.id,
            AuditLog.action == "EVENT_CREATED",
            AuditLog.created_at > datetime.now(timezone.utc) - timedelta(hours=1),
        )
    )
    if recent >= 5:
        abort(429, description="Event creation limit reached. Try again later")
    event = Event(id=identifier, payload=data, published=False)
    db().add(event)
    db().flush()
    db().add(Membership(event_id=event.id, user_id=g.user.id, role="ORGANIZER"))
    db().add(
        AuditLog(
            actor_user_id=g.user.id,
            event_id=event.id,
            action="EVENT_CREATED",
            resource_type="event",
            resource_id=event.id,
            payload={"requestId": request_id},
        )
    )
    return event_dto(event), 201


@api.put("/events/<identifier>")
@protected
def update_event(identifier):
    access(identifier, ["ORGANIZER"])
    data = schedule(body(["title", "startsAt", "endsAt", "seedArgb", "published"]))
    if not isinstance(data["published"], bool):
        abort(400)
    event = get(Event, identifier, lock=True)
    event.title = data["title"]
    event.starts_at = timestamp(data["startsAt"])
    event.ends_at = timestamp(data["endsAt"])
    event.seed_argb = int(color(data["seedArgb"]), 16)
    if data["published"] and ticket_identity_enabled():
        from .setup import readiness

        db().flush()
        if not readiness(event)["ready"]:
            abort(409, description="Complete event setup before publishing")
    event.published = data["published"]
    return event_dto(event)


@api.put("/events/<identifier>/seed")
@protected
def update_seed(identifier):
    access(identifier, ["ORGANIZER"])
    event = get(Event, identifier, True)
    event.payload = dict(event.payload, seedArgb=color(body(["seedArgb"])["seedArgb"]))
    return "", 204


@api.post("/events/<identifier>/attendees/import")
@protected
def import_attendees(identifier):
    access(identifier, ["ORGANIZER"])
    get(Event, identifier, True)
    data = body(["attendees"])
    if not isinstance(data["attendees"], list) or not 1 <= len(data["attendees"]) <= 500:
        abort(400)
    result = []
    if ticket_identity_enabled():
        from .db import Ticket

        for item in data["attendees"]:
            if not isinstance(item, dict) or not {"name", "email"} <= item.keys() or set(item) - {"name", "email", "group", "needsAccessible"}:
                abort(400)
            address, name = email(item["email"]), text(item["name"], 120)
            matches = db().scalars(select(Ticket).where(Ticket.event_id == identifier, Ticket.holder_email == address)).all()
            if len(matches) > 1:
                abort(409, description="Multiple tickets share this email; use ticket IDs in file import")
            ticket = matches[0] if matches else Ticket(event_id=identifier, holder_name=name, holder_email=address, source="MANUAL")
            db().add(ticket)
            db().flush()
            result.append({"id": ticket.id, "name": ticket.holder_name, "email": ticket.holder_email})
        return result, 201
    for item in data["attendees"]:
        if not isinstance(item, dict) or not {"name", "email"} <= item.keys() or set(item) - {"name", "email", "group", "needsAccessible"}:
            abort(400)
        address, name = email(item["email"]), text(item["name"], 120)
        group = text(item.get("group", ""), 120, 0)
        accessible = item.get("needsAccessible", False)
        if not isinstance(accessible, bool):
            abort(400)
        user = db().scalar(select(User).where(func.lower(User.email) == address))
        if not user:
            user = User(id=uid(), email=address, name=name)
            db().add(user)
            db().flush()
        if not db().get(Membership, (identifier, user.id)):
            db().add(Membership(event_id=identifier, user_id=user.id, role="ATTENDEE"))
        if "group" in item or "needsAccessible" in item:
            audit(identifier, "ATTENDEE_DETAILS", user.id, {"group": group, "needsAccessible": accessible})
        result.append({"id": user.id, "name": user.name, "email": user.email})
    return result, 201


@api.get("/events/<identifier>/attendees")
@protected
def attendees(identifier):
    access(identifier, ["ORGANIZER", "STAFF"])
    if ticket_identity_enabled():
        from .db import Ticket

        member = db().get(Membership, (identifier, g.user.id))
        if member.role == "STAFF":
            abort(403, description="Use admission search for ticket lookup")
        return [{"id": ticket.id, "name": ticket.holder_name, "email": ticket.holder_email or ""}
                for ticket in db().scalars(select(Ticket).where(Ticket.event_id == identifier))]
    users = db().scalars(
        select(User).join(Membership).where(Membership.event_id == identifier, Membership.role == "ATTENDEE")
    ).all()
    return [dict({"id": u.id, "name": u.name, "email": u.email},
                 **latest_metadata(identifier, "ATTENDEE_DETAILS", u.id)) for u in users]


def layout(data):
    number(data["width"], 0.1, 10000)
    number(data["height"], 0.1, 10000)
    if (
        not isinstance(data["seats"], list)
        or len(data["seats"]) > 500
        or not isinstance(data["elements"], list)
        or len(data["elements"]) > 200
    ):
        abort(400)
    seen, labels = set(), set()
    for seat in data["seats"]:
        if (
            not isinstance(seat, dict)
            or set(seat) - {"id", "label", "x", "y", "rotation", "type", "state", "isMine"}
            or not {"id", "label", "x", "y", "rotation", "type", "state"} <= seat.keys()
        ):
            abort(400)
        sid, label = text(seat["id"], 100), text(seat["label"], 40)
        if (
            sid in seen
            or label in labels
            or seat["type"] not in ("STANDARD", "ACCESSIBLE", "VIP", "BLOCKED", "COMPANION")
            or seat["state"] not in ("FREE", "BLOCKED")
        ):
            abort(400)
        seen.add(sid)
        labels.add(label)
        number(seat["x"], 0, data["width"])
        number(seat["y"], 0, data["height"])
        number(seat["rotation"], -360, 360)
        seat["isMine"] = False
    for element in data["elements"]:
        if not isinstance(element, dict) or set(element) != {"kind", "label", "x", "y", "width", "height"}:
            abort(400)
        text(element["kind"], 30)
        text(element["label"], 120)
        for key in ("x", "y", "width", "height"):
            number(element[key])
    return data


@api.post("/events/<identifier>/halls")
@protected
def create_hall(identifier):
    access(identifier, ["ORGANIZER"])
    data = body(["name", "width", "height", "seats", "elements"])
    data["name"] = text(data["name"], 120)
    hall = Hall(id=uid(), event_id=identifier, payload=layout(data))
    db().add(hall)
    return dict(hall.payload, id=hall.id), 201


@api.get("/halls/<identifier>")
@protected
def hall_detail(identifier):
    hall = get(Hall, identifier)
    access(hall.event_id)
    return dict(hall.payload, id=hall.id)


@api.post("/halls/<identifier>/layout")
@protected
def save_layout(identifier):
    hall = get(Hall, identifier, True)
    access(hall.event_id, ["ORGANIZER"])
    sessions = db().scalars(select(Session).where(Session.hall_id == identifier).with_for_update()).all()
    for s in sessions:
        if db().scalar(select(Booking).where(Booking.session_id == s.id)):
            abort(409, description="Unassign bookings before changing the hall layout")
        s.version += 1
    hall.payload = dict(layout(body(["width", "height", "seats", "elements"])), name=hall.payload["name"])
    audit(hall.event_id, "HALL_DRAFT", hall.id, hall.payload)
    audit(hall.event_id, "HALL_STATUS", hall.id, {"published": True})
    return "", 204


@api.post("/sessions")
@protected
def create_session():
    data = schedule(
        body(["eventId", "hallId", "title", "startsAt", "endsAt", "checkInOpensAt", "checkInClosesAt"], ["speaker"]), True
    )
    access(data["eventId"], ["ORGANIZER"])
    hall = get(Hall, data["hallId"], True)
    if hall.event_id != data["eventId"]:
        abort(400)
    row = Session(id=uid(), event_id=hall.event_id, hall_id=hall.id, payload=dict(data, id=uid()))
    db().add(row)
    speaker = text(data.get("speaker", ""), 160, 0)
    audit(row.event_id, "SESSION_DETAILS", row.id, {"speaker": speaker})
    return dict(row.payload, speaker=speaker), 201


def seats(row):
    bookings = db().scalars(select(Booking).where(Booking.session_id == row.id)).all()
    occupied = {b.seat_id: b for b in bookings}
    result = []
    for seat in row.hall.payload["seats"]:
        booking = occupied.get(seat["id"])
        result.append(
            dict(
                seat,
                state=("CHECKED_IN" if booking.checked_in else "ASSIGNED") if booking else seat["state"],
                isMine=bool(booking and booking.user_id == g.user.id),
            )
        )
    return result


@api.get("/sessions/<identifier>/seats")
@protected
def seat_snapshot(identifier):
    row = session(identifier)
    since = request.args.get("since")
    if since is not None and (not since.isdigit() or len(since) > 18):
        abort(400)
    return {"version": row.version, "full": True, "seats": [] if since == str(row.version) else seats(row)}


@api.post("/sessions/<identifier>/assignments/preview")
@protected
def preview(identifier):
    row = session(identifier, ["ORGANIZER"], True)
    if ticket_identity_enabled():
        from .ticket_booking import preview as ticket_preview

        return ticket_preview(row)
    ids = body(["attendeeIds"])["attendeeIds"]
    if (
        not isinstance(ids, list)
        or not 1 <= len(ids) <= 500
        or any(not isinstance(v, str) for v in ids)
        or len(set(ids)) != len(ids)
    ):
        abort(400)
    for user_id in ids:
        member = db().get(Membership, (row.event_id, user_id))
        if not member or member.role != "ATTENDEE":
            abort(400, description="Attendees must belong to the event")
    existing = db().scalars(select(Booking).where(Booking.session_id == identifier)).all()
    assigned = {b.user_id for b in existing}
    pending = [i for i in ids if i not in assigned]
    free = [s for s in seats(row) if s["state"] == "FREE" and s["type"] != "BLOCKED"]
    needs_accessible = {user_id for user_id in pending
                        if latest_metadata(row.event_id, "ATTENDEE_DETAILS", user_id).get("needsAccessible")}
    assignments = {}
    for user_id in sorted(pending, key=lambda value: value not in needs_accessible):
        seat = next((s for s in free if user_id not in needs_accessible or s["type"] == "ACCESSIBLE"), None)
        if seat:
            assignments[user_id] = seat["id"]
            free.remove(seat)
    assignments.update({b.user_id: b.seat_id for b in existing if b.user_id in ids})
    preview_id = uid()
    db().add(
        AuditLog(
            id=preview_id,
            actor_user_id=g.user.id,
            event_id=row.event_id,
            action="SEAT_PREVIEW",
            resource_type="session",
            resource_id=identifier,
            payload={
                "session": identifier,
                "version": row.version,
                "assignments": assignments,
                "expires": time.time() + 300,
            },
        )
    )
    return {
        "previewId": preview_id,
        "baseVersion": row.version,
        "assignments": assignments,
        "unseated": [i for i in pending if i not in assignments],
    }


@api.post("/sessions/<identifier>/assignments/commit")
@protected
def commit(identifier):
    row = session(identifier, ["ORGANIZER"], True)
    if ticket_identity_enabled():
        from .ticket_booking import commit as ticket_commit

        return ticket_commit(row)
    data = body(["previewId", "baseVersion"])
    value = db().scalar(
        select(AuditLog)
        .where(AuditLog.id == text(data["previewId"], 36), AuditLog.action == "SEAT_PREVIEW")
        .with_for_update()
    )
    if (
        not value
        or value.actor_user_id != g.user.id
        or value.event_id != row.event_id
        or value.payload["expires"] <= time.time()
        or value.payload["session"] != identifier
    ):
        abort(404)
    if value.payload["version"] != row.version or data["baseVersion"] != row.version:
        abort(409, description="Seat data changed; preview again")
    for user_id, seat_id in value.payload["assignments"].items():
        if not db().scalar(select(Booking).where(Booking.session_id == identifier, Booking.user_id == user_id)):
            db().add(Booking(session_id=identifier, user_id=user_id, seat_id=seat_id))
    row.version += 1
    value.action = "SEAT_PREVIEW_COMMITTED"
    return "", 204


@api.post("/sessions/<identifier>/seats/<seat_id>/unassign")
@protected
def unassign(identifier, seat_id):
    row = session(identifier, ["ORGANIZER"], True)
    booking = db().scalar(select(Booking).where(Booking.session_id == identifier, Booking.seat_id == seat_id))
    if not booking:
        abort(404)
    if booking.checked_in:
        abort(409, description="Checked-in bookings cannot be unassigned")
    db().delete(booking)
    row.version += 1
    return "", 204


@api.get("/sessions/<identifier>/checkin-codes/current")
@protected
def screen_code(identifier):
    row = session(identifier, ["ORGANIZER", "STAFF"])
    return {
        "token": issue_checkin_code(row, "SCREEN"),
        "type": "SCREEN",
        "expiresAt": datetime.fromtimestamp(time.time() + 30, timezone.utc).isoformat(),
    }


@api.post("/sessions/<identifier>/printed-code/rotate")
@protected
def printed_code(identifier):
    row = session(identifier, ["ORGANIZER"], True)
    row.printed_epoch += 1
    return {
        "token": issue_checkin_code(row, "PRINTED"),
        "type": "PRINTED",
        "expiresAt": None,
    }


def record_checkin(row, user_id):
    if session_phase(row) == "ENDED":
        abort(409, description="Session has ended")
    now = time.time()
    if (
        not timestamp(row.payload["checkInOpensAt"]).timestamp()
        <= now
        <= timestamp(row.payload["checkInClosesAt"]).timestamp()
    ):
        abort(409, description="Check-in is closed")
    booking = db().scalar(
        select(Booking).where(Booking.session_id == row.id, Booking.user_id == user_id).with_for_update()
    )
    if not booking:
        abort(409, description="A seat assignment is required")
    points = 0 if booking.checked_in else 10
    booking.checked_in = booking.checked_in or now
    if points:
        db().add(
            PointsEntry(
                user_id=user_id, event_id=row.event_id, source="SESSION_CHECKIN", source_id=row.id, amount=points
            )
        )
    row.version += bool(points)
    label = next(s["label"] for s in row.hall.payload["seats"] if s["id"] == booking.seat_id)
    return {"status": "checked_in", "seatLabel": label, "pointsAwarded": points}


@api.post("/sessions/<identifier>/checkin")
@protected
def checkin(identifier):
    row = session(identifier, lock=True)
    data = body(["token", "deviceId", "clientTimestamp"], ["ticketId"])
    text(data["deviceId"], 128, 8)
    timestamp(data["clientTimestamp"])
    kind = verify_checkin_code(row, text(data["token"], 4096))
    if ticket_identity_enabled():
        from .ticket_booking import record_checkin as ticket_checkin
        from .ticket_booking import ticket_for_user

        ticket = ticket_for_user(row.event_id, g.user.id, data.get("ticketId"))
        return ticket_checkin(row, ticket)
    # Persist the same metadata fields used by the shared bookings schema.
    booking = db().scalar(select(Booking).where(Booking.session_id == row.id, Booking.user_id == g.user.id))
    if booking:
        booking.checkin_device_id, booking.checkin_code_type = data["deviceId"], kind
    return record_checkin(row, g.user.id)


@api.post("/sessions/<identifier>/checkin/manual")
@protected
def manual_checkin(identifier):
    row = session(identifier, ["ORGANIZER", "STAFF"], True)
    code = text(body(["bookingCode"])["bookingCode"], 128, 6)
    booking = db().scalar(select(Booking).where(Booking.id == code, Booking.session_id == identifier))
    if not booking:
        abort(404)
    if ticket_identity_enabled():
        from .db import Ticket
        from .ticket_booking import record_checkin as ticket_checkin

        return ticket_checkin(row, get(Ticket, booking.ticket_id))
    return record_checkin(row, booking.user_id)


@api.get("/events/<identifier>/pass")
@protected
def attendee_pass(identifier):
    access(identifier)
    event = get(Event, identifier)
    if ticket_identity_enabled():
        from .admission import issue_pass, selected_ticket

        ticket = selected_ticket(identifier)
        if ticket is None:
            return {"code": "ticket_selection_required", "message": "Choose a ticket to view its pass"}, 409
        return issue_pass(ticket)
    return {
        "token": signed({"event": identifier, "sub": g.user.id}, "pass", 300),
        "expiresAt": datetime.fromtimestamp(time.time() + 300, timezone.utc).isoformat(),
        "attendeeName": g.user.name,
        "eventTitle": event.payload["title"],
    }


@api.post("/events/<identifier>/passes/verify")
@protected
def verify_pass(identifier):
    access(identifier, ["ORGANIZER", "STAFF"])
    if ticket_identity_enabled():
        from .admission import outcome, staff_event

        staff_event(identifier)
        return outcome(identifier, text(body(["token"])["token"], 4096))
    claims = decode(text(body(["token"])["token"], 4096), "pass")
    if claims.get("event") != identifier or not db().get(Membership, (identifier, claims.get("sub"))):
        abort(400)
    user = get(User, claims["sub"])
    return {"attendeeName": user.name, "eventTitle": get(Event, identifier).payload["title"]}


@api.route("/sessions/<identifier>/polls", methods=["GET", "POST"])
@protected
def polls(identifier):
    session(identifier, ["ORGANIZER"] if request.method == "POST" else None)
    if request.method == "GET":
        return [
            dict(p.payload, id=p.id, sessionId=identifier, status=effective_poll_status(p))
            for p in db().scalars(select(Poll).where(Poll.session_id == identifier))
        ]
    data = body(["question", "options"])
    if not isinstance(data["options"], list) or not 2 <= len(data["options"]) <= 8:
        abort(400)
    payload = {
        "question": text(data["question"], 300, 3),
        "options": [text(o, 160) for o in data["options"]],
        "status": "OPEN",
    }
    poll = Poll(id=uid(), session_id=identifier, payload=payload)
    db().add(poll)
    return dict(payload, id=poll.id, sessionId=identifier), 201


@api.post("/polls/<identifier>/answer")
@protected
def answer(identifier):
    poll = get(Poll, identifier, True)
    session(poll.session_id)
    option = number(body(["optionIndex"])["optionIndex"], 0, len(poll.payload["options"]) - 1, True)
    if effective_poll_status(poll) != "OPEN" or db().get(Answer, (identifier, g.user.id)):
        abort(409)
    db().add(Answer(poll_id=identifier, user_id=g.user.id, option=option))
    return "", 204


@api.post("/polls/<identifier>/close")
@protected
def close_poll(identifier):
    poll = get(Poll, identifier, True)
    session(poll.session_id, ["ORGANIZER"])
    poll.payload = dict(poll.payload, status="CLOSED")
    return "", 204


@api.post("/polls/<identifier>/status")
@protected
def poll_status(identifier):
    poll = get(Poll, identifier, True)
    row = session(poll.session_id, ["ORGANIZER"])
    status = text(body(["status"])["status"], 10)
    if status not in ("OPEN", "PAUSED", "CLOSED") or poll.status == "CLOSED":
        abort(409)
    # The shared schema permits OPEN/CLOSED; pause is durable event-scoped metadata.
    poll.payload = dict(poll.payload, status="CLOSED" if status == "CLOSED" else "OPEN")
    audit(row.event_id, "POLL_STATUS", poll.id, {"status": status})
    return "", 204


def effective_poll_status(poll):
    if poll.status == "CLOSED":
        return "CLOSED"
    row = get(Session, poll.session_id)
    return latest_metadata(row.event_id, "POLL_STATUS", poll.id).get("status", poll.status)


@api.get("/polls/<identifier>/results")
@protected
def results(identifier):
    poll = get(Poll, identifier)
    session(poll.session_id)
    answers = db().scalars(select(Answer).where(Answer.poll_id == identifier)).all()
    counts = [sum(a.option == i for a in answers) for i in range(len(poll.payload["options"]))]
    return {"pollId": identifier, "counts": counts, "total": sum(counts)}


def progress(event_id, user_id):
    attendance = len(set(b.session_id for b in (
        db()
        .scalars(
            select(Booking)
            .join(Session)
            .where(Session.event_id == event_id, Booking.user_id == user_id, Booking.checked_in_at.is_not(None))
        )
        .all()
    )))
    answers = len(
        db()
        .scalars(select(Answer).join(Poll).join(Session).where(Session.event_id == event_id, Answer.user_id == user_id))
        .all()
    )
    return {"SESSIONS_CHECKED_IN": attendance, "POLLS_ANSWERED": answers}


def quest_dtos(event_id, user_id, award=False):
    current = progress(event_id, user_id)
    result = []
    for q in db().scalars(select(Quest).where(Quest.event_id == event_id)):
        value = current[q.payload["type"]]
        completed = value >= q.payload["target"]
        if award and completed and not db().get(Award, (q.id, user_id)):
            db().add(Award(quest_id=q.id, user_id=user_id))
        result.append(dict(q.payload, id=q.id, current=value, completed=completed))
    return result


@api.route("/events/<identifier>/quests", methods=["GET", "POST"])
@protected
def quests(identifier):
    access(identifier, ["ORGANIZER"] if request.method == "POST" else None)
    if request.method == "GET":
        return quest_dtos(identifier, g.user.id)
    data = body(["type", "target", "points", "badgeId"])
    if data["type"] not in ("SESSIONS_CHECKED_IN", "POLLS_ANSWERED"):
        abort(400)
    number(data["target"], 1, 100, True)
    number(data["points"], 0, 1000, True)
    badge_id = text(data.pop("badgeId"), 100)
    data["badge"] = {
        "id": badge_id,
        "name": "Full House" if data["type"] == "SESSIONS_CHECKED_IN" else "Voice",
        "description": f"Complete {data['target']} {data['type'].lower().replace('_', ' ')}",
    }
    badge_uuid = canonical_id(badge_id, identifier)
    badge = db().get(Badge, badge_uuid)
    if badge and badge.event_id != identifier:
        abort(400)
    if not badge:
        badge = Badge(
            id=badge_uuid, event_id=identifier, name=data["badge"]["name"], description=data["badge"]["description"]
        )
    quest = Quest(
        id=uid(), event_id=identifier, type=data["type"], target=data["target"], points=data["points"], badge=badge
    )
    db().add(quest)
    return dict(quest.payload, id=quest.id, current=0, completed=False), 201


@api.put("/events/<identifier>/quests/<quest_id>")
@protected
def update_quest(identifier, quest_id):
    access(identifier, ["ORGANIZER"])
    try:
        quest_id = str(uuid.UUID(quest_id))
    except (ValueError, TypeError, AttributeError):
        abort(400)
    quest = get(Quest, quest_id, lock=True)
    if quest.event_id != identifier:
        abort(404)
    data = body(["type", "target", "points", "badgeId"])
    if data["type"] not in ("SESSIONS_CHECKED_IN", "POLLS_ANSWERED"):
        abort(400)
    number(data["target"], 1, 100, True)
    number(data["points"], 0, 1000, True)
    badge_id = canonical_id(text(data["badgeId"], 100), identifier)
    badge = db().get(Badge, badge_id)
    if badge and badge.event_id != identifier:
        abort(400)
    badge_name = "Full House" if data["type"] == "SESSIONS_CHECKED_IN" else "Voice"
    badge_description = f"Complete {data['target']} {data['type'].lower().replace('_', ' ')}"
    if badge is None:
        badge = Badge(id=badge_id, event_id=identifier, name=badge_name, description=badge_description)
        db().add(badge)
    else:
        badge.name, badge.description = badge_name, badge_description
    quest.type, quest.target, quest.points, quest.badge = data["type"], data["target"], data["points"], badge
    return dict(quest.payload, id=quest.id, current=0, completed=False)


def leaderboard(event_id):
    users = db().scalars(select(User).join(Membership).where(Membership.event_id == event_id)).all()
    result = []
    for user in users:
        current = progress(event_id, user.id)
        points = current["SESSIONS_CHECKED_IN"] * 10 + sum(
            q["points"] for q in quest_dtos(event_id, user.id) if q["completed"]
        )
        result.append(
            {"displayName": user.name, "points": points, "isCurrentUser": user.id == g.user.id, "_id": user.id}
        )
    result.sort(key=lambda v: (-v["points"], v["_id"]))
    for rank, value in enumerate(result, 1):
        value.pop("_id")
        value["rank"] = rank
    return result


@api.get("/events/<identifier>/leaderboard")
@protected
def rankings(identifier):
    access(identifier)
    return leaderboard(identifier)


@api.get("/events/<identifier>/wrapped/me")
@protected
def wrapped(identifier):
    access(identifier)
    if ticket_identity_enabled():
        from .db import WrappedState

        generation = db().get(WrappedState, identifier)
        if not generation or generation.state != "GENERATED":
            return {"code": "wrapped_pending", "message": "Your event Wrapped is not ready yet"}, 409
    values = progress(identifier, g.user.id)
    quests = quest_dtos(identifier, g.user.id)
    rank = next(v for v in leaderboard(identifier) if v["isCurrentUser"])
    return {
        "sessionsAttended": values["SESSIONS_CHECKED_IN"],
        "pollsAnswered": values["POLLS_ANSWERED"],
        "points": rank["points"],
        "rank": rank["rank"],
        "badges": [q["badge"] for q in quests if q["completed"]],
    }


@api.post("/events/<identifier>/wrapped/generate")
@protected
def generate_wrapped(identifier):
    access(identifier, ["ORGANIZER"])
    for member in db().scalars(select(Membership).where(Membership.event_id == identifier).with_for_update()):
        quest_dtos(identifier, member.user_id, True)
    if ticket_identity_enabled():
        from .db import WrappedState

        state = db().get(WrappedState, identifier)
        if not state:
            state = WrappedState(event_id=identifier)
            db().add(state)
        state.state, state.generated_at = "GENERATED", datetime.now(timezone.utc)
    return "", 202


@api.get("/events/<identifier>/occupancy")
@protected
def occupancy(identifier):
    access(identifier, ["ORGANIZER"])
    result = []
    now = time.time()
    for row in db().scalars(select(Session).where(Session.event_id == identifier)):
        bookings = db().scalars(select(Booking).where(Booking.session_id == row.id)).all()
        checked = sum(bool(b.checked_in) for b in bookings)
        capacity = sum(s["type"] != "BLOCKED" and s["state"] != "BLOCKED" for s in row.hall.payload["seats"])
        result.append(
            {
                "sessionId": row.id,
                "capacity": capacity,
                "assigned": len(bookings),
                "checkedIn": checked,
                "noShows": len(bookings) - checked
                if now > timestamp(row.payload["checkInClosesAt"]).timestamp()
                else 0,
            }
        )
    return result
