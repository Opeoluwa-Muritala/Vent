"""ORM mappings for the populated Flyway schema, shared with Ktor."""

import secrets
import uuid
from datetime import datetime, timezone

from flask import g
from sqlalchemy import (
    JSON,
    BigInteger,
    Boolean,
    Column,
    DateTime,
    Float,
    ForeignKey,
    Index,
    Integer,
    LargeBinary,
    String,
    Text,
    UniqueConstraint,
    Uuid,
    func,
)
from sqlalchemy.dialects.postgresql import JSONB
from sqlalchemy.orm import DeclarativeBase, relationship

UUID = Uuid(as_uuid=False)
DOCUMENT = JSON().with_variant(JSONB(), "postgresql")


def uid():
    return str(uuid.uuid4())


def canonical_id(value, namespace):
    try:
        return str(uuid.UUID(value))
    except (ValueError, TypeError, AttributeError):
        return str(uuid.uuid5(uuid.NAMESPACE_URL, namespace + ":" + str(value)))


def instant(value):
    if isinstance(value, str):
        value = datetime.fromisoformat(value.replace("Z", "+00:00"))
    return value.replace(tzinfo=timezone.utc) if value.tzinfo is None else value.astimezone(timezone.utc)


def iso(value):
    return instant(value).isoformat()


class Base(DeclarativeBase):
    pass


class User(Base):
    __tablename__ = "users"
    id = Column(UUID, primary_key=True, default=uid)
    email = Column(String(254), nullable=False)
    name = Column(String(120), nullable=False)
    __table_args__ = (Index("users_email_lower_unique", func.lower(email), unique=True),)
    created_at = Column(DateTime(timezone=True), nullable=False, server_default=func.now())
    preference_row = relationship("UserPreference", uselist=False, cascade="all, delete-orphan")

    @property
    def preferences(self):
        return self.preference_row.payload if self.preference_row else {"bookmarks": [], "preferences": []}

    @preferences.setter
    def preferences(self, value):
        if self.preference_row:
            self.preference_row.payload = value
        else:
            self.preference_row = UserPreference(payload=value)


class UserPreference(Base):
    __tablename__ = "user_preferences"
    user_id = Column(UUID, ForeignKey("users.id"), primary_key=True)
    payload = Column(DOCUMENT, nullable=False)


class OtpCode(Base):
    __tablename__ = "otp_codes"
    id = Column(UUID, primary_key=True, default=uid)
    email = Column(String(254), nullable=False)
    code_hash = Column(String(64), nullable=False)
    requested_ip_hash = Column(String(64), nullable=False)
    expires_at = Column(DateTime(timezone=True), nullable=False)
    attempts = Column(Integer, nullable=False, default=0)
    consumed_at = Column(DateTime(timezone=True))
    created_at = Column(DateTime(timezone=True), nullable=False, default=lambda: datetime.now(timezone.utc))


class RefreshToken(Base):
    __tablename__ = "refresh_tokens"
    id = Column(UUID, primary_key=True, default=uid)
    user_id = Column(UUID, ForeignKey("users.id"), nullable=False)
    token_hash = Column(String(64), nullable=False, unique=True)
    expires_at = Column(DateTime(timezone=True), nullable=False)
    revoked_at = Column(DateTime(timezone=True))
    replaced_by = Column(UUID, ForeignKey("refresh_tokens.id"))
    created_at = Column(DateTime(timezone=True), nullable=False, server_default=func.now())


class Event(Base):
    __tablename__ = "events"
    id = Column(UUID, primary_key=True, default=uid)
    title = Column(String(160), nullable=False)
    starts_at = Column(DateTime(timezone=True), nullable=False)
    ends_at = Column(DateTime(timezone=True), nullable=False)
    seed_argb = Column(BigInteger, nullable=False)
    cover_image_url = Column(Text)
    published = Column(Boolean, nullable=False, default=True)

    @property
    def payload(self):
        return {
            "title": self.title,
            "startsAt": iso(self.starts_at),
            "endsAt": iso(self.ends_at),
            "seedArgb": f"{self.seed_argb:08X}",
        }

    @payload.setter
    def payload(self, value):
        self.title = value["title"]
        self.starts_at, self.ends_at = instant(value["startsAt"]), instant(value["endsAt"])
        self.seed_argb = int(value["seedArgb"], 16)
        if "coverImageUrl" in value:
            self.cover_image_url = value["coverImageUrl"]


class Membership(Base):
    __tablename__ = "user_roles"
    event_id = Column(UUID, ForeignKey("events.id"), primary_key=True)
    user_id = Column(UUID, ForeignKey("users.id"), primary_key=True)
    role = Column(String(20), nullable=False)


class EventImage(Base):
    __tablename__ = "event_images"
    event_id = Column(UUID, ForeignKey("events.id"), primary_key=True)
    subject = Column(String(36), primary_key=True)
    object_key = Column(String(300), nullable=False)


class Hall(Base):
    __tablename__ = "halls"
    id = Column(UUID, primary_key=True, default=uid)
    event_id = Column(UUID, ForeignKey("events.id"), nullable=False)
    name = Column(String(120), nullable=False)
    width = Column(Float, nullable=False)
    height = Column(Float, nullable=False)
    seat_rows = relationship("Seat", cascade="all, delete-orphan", order_by="Seat.label")
    element_rows = relationship("HallElement", cascade="all, delete-orphan")

    @property
    def payload(self):
        return {
            "name": self.name,
            "width": self.width,
            "height": self.height,
            "seats": [s.payload for s in self.seat_rows],
            "elements": [e.payload for e in self.element_rows],
        }

    @payload.setter
    def payload(self, value):
        self.name, self.width, self.height = value["name"], value["width"], value["height"]
        existing = {row.id: row for row in self.seat_rows}
        selected = []
        for data in value["seats"]:
            identifier = canonical_id(data["id"], self.id)
            seat = existing.get(identifier) or Seat(id=identifier)
            for field in ("label", "x", "y", "rotation", "type"):
                setattr(seat, field, data[field])
            if data["state"] == "BLOCKED":
                seat.type = "BLOCKED"
            selected.append(seat)
        self.seat_rows = selected
        self.element_rows = [HallElement(id=uid(), **data) for data in value["elements"]]


class Seat(Base):
    __tablename__ = "seats"
    __table_args__ = (UniqueConstraint("hall_id", "label"), UniqueConstraint("hall_id", "x", "y"))
    id = Column(UUID, primary_key=True, default=uid)
    hall_id = Column(UUID, ForeignKey("halls.id"), nullable=False)
    label = Column(String(40), nullable=False)
    x = Column(Float, nullable=False)
    y = Column(Float, nullable=False)
    rotation = Column(Float, nullable=False, default=0)
    type = Column(String(20), nullable=False)

    @property
    def payload(self):
        return {
            "id": self.id,
            "label": self.label,
            "x": self.x,
            "y": self.y,
            "rotation": self.rotation,
            "type": self.type,
            "state": "BLOCKED" if self.type == "BLOCKED" else "FREE",
            "isMine": False,
        }


class HallElement(Base):
    __tablename__ = "hall_elements"
    id = Column(UUID, primary_key=True, default=uid)
    hall_id = Column(UUID, ForeignKey("halls.id"), nullable=False)
    kind = Column(String(30), nullable=False)
    label = Column(String(120), nullable=False)
    x = Column(Float, nullable=False)
    y = Column(Float, nullable=False)
    width = Column(Float, nullable=False)
    height = Column(Float, nullable=False)

    @property
    def payload(self):
        return {field: getattr(self, field) for field in ("kind", "label", "x", "y", "width", "height")}


class Session(Base):
    __tablename__ = "sessions"
    id = Column(UUID, primary_key=True, default=uid)
    event_id = Column(UUID, ForeignKey("events.id"), nullable=False)
    hall_id = Column(UUID, ForeignKey("halls.id"), nullable=False)
    title = Column(String(160), nullable=False)
    starts_at = Column(DateTime(timezone=True), nullable=False)
    ends_at = Column(DateTime(timezone=True), nullable=False)
    checkin_opens_at = Column(DateTime(timezone=True), nullable=False)
    checkin_closes_at = Column(DateTime(timezone=True), nullable=False)
    version = Column("seat_version", BigInteger, nullable=False, default=0)
    hall = relationship(Hall)
    secret = relationship("SessionSecret", uselist=False, cascade="all, delete-orphan")

    @property
    def payload(self):
        return {
            "id": self.id,
            "eventId": self.event_id,
            "hallId": self.hall_id,
            "title": self.title,
            "startsAt": iso(self.starts_at),
            "endsAt": iso(self.ends_at),
            "checkInOpensAt": iso(self.checkin_opens_at),
            "checkInClosesAt": iso(self.checkin_closes_at),
        }

    @payload.setter
    def payload(self, value):
        self.title = value["title"]
        for api, field in (
            ("startsAt", "starts_at"),
            ("endsAt", "ends_at"),
            ("checkInOpensAt", "checkin_opens_at"),
            ("checkInClosesAt", "checkin_closes_at"),
        ):
            setattr(self, field, instant(value[api]))
        if self.secret is None:
            self.secret = SessionSecret(hmac_key=secrets.token_bytes(32), printed_epoch=1)

    @property
    def printed_epoch(self):
        return self.secret.printed_epoch if self.secret else 1

    @printed_epoch.setter
    def printed_epoch(self, value):
        if self.secret is None:
            self.secret = SessionSecret(hmac_key=secrets.token_bytes(32), printed_epoch=value)
        else:
            self.secret.printed_epoch = value


class SessionSecret(Base):
    __tablename__ = "session_secrets"
    session_id = Column(UUID, ForeignKey("sessions.id"), primary_key=True)
    hmac_key = Column(LargeBinary, nullable=False)
    printed_epoch = Column(Integer, nullable=False, default=1)


class Booking(Base):
    __tablename__ = "bookings"
    # Legacy user uniqueness remains authoritative until the ticket booking switch.
    __table_args__ = (UniqueConstraint("session_id", "seat_id"), UniqueConstraint("session_id", "user_id"))
    id = Column(UUID, primary_key=True, default=uid)
    session_id = Column(UUID, ForeignKey("sessions.id"), nullable=False)
    user_id = Column(UUID, ForeignKey("users.id"))
    ticket_id = Column(UUID, ForeignKey("event_tickets.id"))
    seat_id = Column(UUID, ForeignKey("seats.id"), nullable=False)
    checked_in_at = Column(DateTime(timezone=True))
    checkin_device_id = Column(String(128))
    checkin_code_type = Column(String(20))

    @property
    def checked_in(self):
        return instant(self.checked_in_at).timestamp() if self.checked_in_at else None

    @checked_in.setter
    def checked_in(self, value):
        self.checked_in_at = datetime.fromtimestamp(value, timezone.utc) if value is not None else None


class Poll(Base):
    __tablename__ = "polls"
    id = Column(UUID, primary_key=True, default=uid)
    session_id = Column(UUID, ForeignKey("sessions.id"), nullable=False)
    question = Column(String(300), nullable=False)
    options_json = Column(DOCUMENT, nullable=False)
    status = Column(String(10), nullable=False)
    created_at = Column(DateTime(timezone=True), nullable=False, server_default=func.now())

    @property
    def payload(self):
        return {"question": self.question, "options": self.options_json, "status": self.status}

    @payload.setter
    def payload(self, value):
        self.question, self.options_json, self.status = value["question"], value["options"], value["status"]


class Answer(Base):
    __tablename__ = "poll_answers"
    poll_id = Column(UUID, ForeignKey("polls.id"), primary_key=True)
    user_id = Column(UUID, ForeignKey("users.id"), primary_key=True)
    option = Column("option_index", Integer, nullable=False)
    answered_at = Column(DateTime(timezone=True), nullable=False, server_default=func.now())


class Badge(Base):
    __tablename__ = "badges"
    id = Column(UUID, primary_key=True, default=uid)
    event_id = Column(UUID, ForeignKey("events.id"), nullable=False)
    name = Column(String(100), nullable=False)
    description = Column(String(300), nullable=False)


class Quest(Base):
    __tablename__ = "quests"
    id = Column(UUID, primary_key=True, default=uid)
    event_id = Column(UUID, ForeignKey("events.id"), nullable=False)
    type = Column(String(50), nullable=False)
    target = Column(Integer, nullable=False)
    points = Column(Integer, nullable=False)
    badge_id = Column(UUID, ForeignKey("badges.id"), nullable=False)
    badge = relationship(Badge)

    @property
    def payload(self):
        return {
            "type": self.type,
            "target": self.target,
            "points": self.points,
            "badge": {"id": self.badge.id, "name": self.badge.name, "description": self.badge.description},
        }


class Award(Base):
    __tablename__ = "quest_completions"
    quest_id = Column(UUID, ForeignKey("quests.id"), primary_key=True)
    user_id = Column(UUID, ForeignKey("users.id"), primary_key=True)
    completed_at = Column(DateTime(timezone=True), nullable=False, server_default=func.now())


class AuditLog(Base):
    __tablename__ = "audit_log"
    id = Column(UUID, primary_key=True, default=uid)
    actor_user_id = Column(UUID, ForeignKey("users.id"))
    event_id = Column(UUID, ForeignKey("events.id"))
    action = Column(String(80), nullable=False)
    resource_type = Column(String(50), nullable=False)
    resource_id = Column(UUID)
    payload = Column("metadata_json", DOCUMENT, nullable=False)
    created_at = Column(DateTime(timezone=True), nullable=False, server_default=func.now())


class PointsEntry(Base):
    __tablename__ = "points_ledger"
    __table_args__ = (UniqueConstraint("user_id", "event_id", "source", "source_id"),)
    id = Column(UUID, primary_key=True, default=uid)
    user_id = Column(UUID, ForeignKey("users.id"), nullable=False)
    event_id = Column(UUID, ForeignKey("events.id"), nullable=False)
    source = Column(String(80), nullable=False)
    source_id = Column(UUID)
    amount = Column(Integer, nullable=False)
    created_at = Column(DateTime(timezone=True), nullable=False, server_default=func.now())


def db():
    return g.db
