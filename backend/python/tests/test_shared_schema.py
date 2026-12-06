"""Start with relational rows as written by Ktor, without Flask API seeding."""

import hashlib
import hmac
import uuid
from datetime import datetime, timedelta, timezone

import jwt
from sqlalchemy import func, select
from sqlalchemy.orm import Session as DatabaseSession

from vent_backend.db import Event, Hall, Membership, OtpCode, Poll, RefreshToken, Seat, Session, SessionSecret, User

USER = "50000000-0000-0000-0000-000000000001"
EVENT = "10000000-0000-0000-0000-000000000001"
HALL = "20000000-0000-0000-0000-000000000001"
SESSION = "30000000-0000-0000-0000-000000000001"
SEAT = "60000000-0000-0000-0000-000000000001"
POLL = "40000000-0000-0000-0000-000000000001"


def existing_rows(app):
    now = datetime.now(timezone.utc)
    with app.extensions["engine"].begin() as connection:
        connection.execute(
            User.__table__.insert().values(id=USER, name="Existing Organizer", email="organizer@example.com")
        )
        connection.execute(
            Event.__table__.insert().values(
                id=EVENT,
                title="Existing Summit",
                starts_at=now,
                ends_at=now + timedelta(days=1),
                seed_argb=int("FF6750A4", 16),
                published=True,
            )
        )
        connection.execute(Membership.__table__.insert().values(user_id=USER, event_id=EVENT, role="ORGANIZER"))
        connection.execute(
            Hall.__table__.insert().values(id=HALL, event_id=EVENT, name="Existing Hall", width=12, height=8)
        )
        connection.execute(
            Seat.__table__.insert().values(id=SEAT, hall_id=HALL, label="B4", x=2, y=3, rotation=0, type="VIP")
        )
        connection.execute(
            Session.__table__.insert().values(
                id=SESSION,
                event_id=EVENT,
                hall_id=HALL,
                title="Existing Session",
                starts_at=now,
                ends_at=now + timedelta(hours=1),
                checkin_opens_at=now - timedelta(minutes=10),
                checkin_closes_at=now + timedelta(hours=1),
                seat_version=7,
            )
        )
        connection.execute(
            SessionSecret.__table__.insert().values(
                session_id=SESSION, hmac_key=b"test-session-key" * 4, printed_epoch=3
            )
        )
        connection.execute(
            Poll.__table__.insert().values(
                id=POLL, session_id=SESSION, question="Existing question?", options_json=["One", "Two"], status="OPEN"
            )
        )


def ktor_token(app):
    now = datetime.now(timezone.utc)
    return jwt.encode(
        {
            "sub": USER,
            "jti": str(uuid.uuid4()),
            "iss": "vent-api",
            "aud": "vent-clients",
            "iat": now,
            "exp": now + timedelta(minutes=10),
        },
        app.config["SECRET_KEY"],
        algorithm="HS256",
    )


def test_existing_ktor_identity_reads_the_same_events_hall_sessions_and_polls(client, app):
    existing_rows(app)
    headers = {"Authorization": "Bearer " + ktor_token(app)}
    identity = client.get("/api/v1/me", headers=headers).json
    assert identity == {
        "id": USER,
        "email": "organizer@example.com",
        "role": "ORGANIZER",
        "canCreateEvent": False,
    }
    event = client.get("/api/v1/events", headers=headers).json[0]
    assert event["id"] == EVENT and event["title"] == "Existing Summit"
    assert event["sessions"][0]["id"] == SESSION
    hall = client.get(f"/api/v1/halls/{HALL}", headers=headers).json
    assert hall["seats"][0]["id"] == SEAT and hall["seats"][0]["label"] == "B4"
    assert client.get(f"/api/v1/sessions/{SESSION}/seats", headers=headers).json["version"] == 7
    assert client.get(f"/api/v1/sessions/{SESSION}/polls", headers=headers).json[0]["id"] == POLL


def test_existing_ktor_otp_logs_in_without_replacing_user_or_role(client, app):
    existing_rows(app)
    code = "123456"
    hashed = hmac.new(
        app.config["SECRET_KEY"].encode(), f"otp:organizer@example.com:{code}".encode(), hashlib.sha256
    ).hexdigest()
    with DatabaseSession(app.extensions["engine"]) as database:
        database.add(
            OtpCode(
                email="organizer@example.com",
                code_hash=hashed,
                requested_ip_hash="a" * 64,
                expires_at=datetime.now(timezone.utc) + timedelta(minutes=10),
            )
        )
        database.commit()
    response = client.post("/api/v1/auth/otp/verify", json={"email": "organizer@example.com", "code": code})
    assert response.status_code == 200, response.json
    headers = {"Authorization": "Bearer " + response.json["accessToken"]}
    identity = client.get("/api/v1/me", headers=headers).json
    assert identity["id"] == USER and identity["email"] == "organizer@example.com"
    assert identity["role"] == "ORGANIZER" and identity["canCreateEvent"] is False
    with DatabaseSession(app.extensions["engine"]) as database:
        assert database.scalar(select(func.count()).select_from(User)) == 1
        assert database.get(User, USER).name == "Existing Organizer"
        assert database.scalar(select(OtpCode)).consumed_at is not None
        token_hash = database.scalar(select(RefreshToken)).token_hash
        assert token_hash == hashlib.sha256(response.json["refreshToken"].encode()).hexdigest()


def test_existing_ktor_refresh_record_rotates_in_the_shared_table(client, app):
    existing_rows(app)
    raw = "r" * 64
    identifier = str(uuid.uuid4())
    with DatabaseSession(app.extensions["engine"]) as database:
        database.add(
            RefreshToken(
                id=identifier,
                user_id=USER,
                token_hash=hashlib.sha256(raw.encode()).hexdigest(),
                expires_at=datetime.now(timezone.utc) + timedelta(days=1),
            )
        )
        database.commit()
    response = client.post("/api/v1/auth/refresh", json={"refreshToken": raw})
    assert response.status_code == 200, response.json
    with DatabaseSession(app.extensions["engine"]) as database:
        previous = database.get(RefreshToken, identifier)
        assert previous.revoked_at is not None and previous.replaced_by is not None
        assert database.get(RefreshToken, previous.replaced_by).user_id == USER


def test_bad_identifiers_are_rejected_without_database_errors(client, app):
    existing_rows(app)
    result = client.get("/api/v1/events/not-a-uuid", headers={"Authorization": "Bearer " + ktor_token(app)})
    assert result.status_code == 400
