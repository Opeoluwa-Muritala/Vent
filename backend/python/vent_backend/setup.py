"""Event readiness and event-local agenda validation."""

from datetime import datetime, timezone
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from flask import Blueprint, abort
from sqlalchemy import select

from .auth import protected
from .db import AuditLog, EventSetup, Hall, Session, SessionMetadata, db, uid
from .shared_schema import instant, iso
from .tickets import enabled, organizer_event
from .validation import body, text

setup_api = Blueprint("setup", __name__)


@setup_api.before_request
def require_capability():
    if not enabled():
        abort(404)


def zone(value):
    if not isinstance(value, str) or len(value) > 80:
        raise ValueError("Choose a valid IANA timezone")
    try:
        return ZoneInfo(value)
    except (ZoneInfoNotFoundError, ValueError):
        raise ValueError("Choose a valid IANA timezone") from None


def local_time(day, clock, tz):
    naive = datetime.fromisoformat(day + "T" + clock)
    if naive.tzinfo is not None:
        raise ValueError("Use local date and time without an offset")
    candidates = set()
    for fold in (0, 1):
        local = naive.replace(tzinfo=tz, fold=fold)
        utc = local.astimezone(timezone.utc)
        if utc.astimezone(tz).replace(tzinfo=None) == naive:
            candidates.add(utc)
    if len(candidates) != 1:
        raise ValueError("Local time is ambiguous or does not exist; correct it before import")
    return candidates.pop()


def valid_window(start, end, opens, closes):
    return opens < start < end and opens < closes < end


def agenda_rows(event_id, raw_rows):
    setup = db().get(EventSetup, event_id)
    if not setup:
        abort(409, description="Set the event timezone before importing agenda")
    tz = zone(setup.timezone)
    halls = {row.id for row in db().scalars(select(Hall).where(Hall.event_id == event_id))}
    existing = db().scalars(select(Session).where(Session.event_id == event_id)).all()
    staged, issues, targets = [], [], set()
    for number, raw in raw_rows:
        try:
            required = {"title", "date", "start", "end", "checkInOpens", "checkInCloses", "hallId"}
            if not required <= raw.keys():
                raise ValueError("Use the agenda template headings")
            title, hall = raw["title"].strip(), raw["hallId"].strip()
            if not title or len(title) > 160 or hall not in halls:
                raise ValueError("Supply a title and explicitly mapped event hall ID")
            start, end, opens, closes = [local_time(raw["date"].strip(), raw[key].strip(), tz)
                                          for key in ("start", "end", "checkInOpens", "checkInCloses")]
            if not valid_window(start, end, opens, closes):
                raise ValueError("Invalid session or check-in window")
            identifier = raw.get("sessionId", "").strip()
            matches = [row for row in existing if row.id == identifier] if identifier else [
                row for row in existing if row.title == title and row.hall_id == hall and instant(row.starts_at) == start
            ]
            if (identifier and not matches) or len(matches) > 1:
                raise ValueError("Session match is missing or ambiguous")
            target = matches[0] if matches else None
            key = target.id if target else (title, hall, iso(start))
            if key in targets:
                raise ValueError("Duplicate session target in file")
            targets.add(key)
            speakers = [name.strip() for name in raw.get("speakers", "").split(";") if name.strip()]
            if len(speakers) > 20 or any(len(name) > 120 for name in speakers):
                raise ValueError("Use at most 20 speaker names of 120 characters")
            staged.append(dict(row=number, title=title, hallId=hall, startsAt=iso(start), endsAt=iso(end),
                               checkInOpensAt=iso(opens), checkInClosesAt=iso(closes), speakers=speakers,
                               targetId=target.id if target else None, targetVersion=target.version if target else None,
                               previous=target.payload if target else None))
        except (ValueError, TypeError, KeyError) as error:
            issues.append({"row": number, "message": str(error), "blocking": True})
    return staged, issues


def apply_agenda(event_id, rows):
    added = updated = 0
    for value in rows:
        hall = db().get(Hall, value["hallId"])
        if not hall or hall.event_id != event_id:
            abort(409, description="Hall changed; preview again")
        target = db().get(Session, value["targetId"]) if value["targetId"] else None
        if target and (target.event_id != event_id or target.version != value["targetVersion"] or target.payload != value["previous"]):
            abort(409, description="Session changed; preview again")
        if not target:
            target = Session(id=uid(), event_id=event_id, hall_id=hall.id)
            db().add(target)
            added += 1
        else:
            updated += 1
            if target.hall_id != hall.id:
                abort(409, description="Move seated sessions manually before importing")
        target.payload = value
        db().flush()
        metadata = db().get(SessionMetadata, target.id)
        if not metadata:
            metadata = SessionMetadata(session_id=target.id)
            db().add(metadata)
        metadata.speakers = value["speakers"]
    return {"added": added, "updated": updated, "total": len(rows)}


def readiness(event):
    config = db().get(EventSetup, event.id)
    issues = []
    if not event.title.strip() or instant(event.ends_at) <= instant(event.starts_at):
        issues.append("Complete event title and date range")
    if not config or not config.venue.strip():
        issues.append("Set venue and timezone")
    else:
        try:
            zone(config.timezone)
        except ValueError:
            issues.append("Choose a valid timezone")
    if not config or config.attendee_source not in {"MANUAL", "FILE", "PROVIDER"}:
        issues.append("Confirm an attendee source")
    sessions = db().scalars(select(Session).where(Session.event_id == event.id)).all()
    if not sessions:
        issues.append("Add at least one session")
    for session in sessions:
        hall = db().get(Hall, session.hall_id)
        if not hall or hall.event_id != event.id or not valid_window(*map(instant, (
            session.starts_at, session.ends_at, session.checkin_opens_at, session.checkin_closes_at,
        ))):
            issues.append(f"Correct hall or timing for {session.title}")
        if instant(session.starts_at) < instant(event.starts_at) or instant(session.ends_at) > instant(event.ends_at):
            issues.append(f"Session outside event range: {session.title}")
        published = db().scalar(select(AuditLog).where(
            AuditLog.event_id == event.id, AuditLog.action == "HALL_STATUS", AuditLog.resource_id == session.hall_id,
        ).order_by(AuditLog.created_at.desc(), AuditLog.id.desc()).limit(1))
        if not published or not published.payload.get("published"):
            issues.append(f"Publish seating for {session.title}")
    return {"ready": not issues, "issues": issues, "published": event.published,
            "timezone": config.timezone if config else None, "venue": config.venue if config else None,
            "attendeeSource": config.attendee_source if config else None}


@setup_api.route("/events/<event_id>/setup", methods=["GET", "PUT"])
@protected
def event_setup(event_id):
    from flask import request

    event = organizer_event(event_id)
    if request.method == "PUT":
        data = body(["timezone", "venue"], ["attendeeSource"])
        try:
            zone(data["timezone"])
        except ValueError:
            abort(400, description="Choose a valid IANA timezone")
        if data.get("attendeeSource") not in {None, "MANUAL"}:
            abort(400, description="Imported sources are confirmed by their import workflow")
        row = db().get(EventSetup, event_id)
        if not row:
            row = EventSetup(event_id=event_id)
            db().add(row)
        row.timezone, row.venue = data["timezone"], text(data["venue"], 300)
        if data.get("attendeeSource"):
            row.attendee_source = "MANUAL"
        db().flush()
    return readiness(event)


@setup_api.post("/events/<event_id>/publish")
@protected
def publish(event_id):
    event = organizer_event(event_id)
    result = readiness(event)
    if not result["ready"]:
        return dict(code="setup_incomplete", message="Complete event setup before publishing", **result), 409
    event.published = True
    return dict(result, published=True)
