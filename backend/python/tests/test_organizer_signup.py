import uuid
from datetime import datetime, timedelta, timezone

from conftest import login
from sqlalchemy import event as sql_event
from sqlalchemy import func, select
from sqlalchemy.orm import Session

from vent_backend.db import Event, Membership, User


def event_body():
    now = datetime.now(timezone.utc)
    return {
        "title": "My first event",
        "startsAt": now.isoformat(),
        "endsAt": (now + timedelta(days=1)).isoformat(),
        "seedArgb": "FF6750A4",
        "requestId": str(uuid.uuid4()),
    }


def headers(pair):
    return {"Authorization": "Bearer " + pair["accessToken"]}


def test_verified_organizer_can_create_first_event_without_an_allowlist(client, app):
    app.config["ORGANIZER_EMAILS"] = []
    actor = headers(login(client, app, "new-organizer@example.com"))
    assert client.get("/api/v1/me", headers=actor).json["role"] == "UNASSIGNED"
    assert client.get("/api/v1/events", headers=actor).json == []
    response = client.post("/api/v1/events", headers=actor, json=event_body())
    assert response.status_code == 201, response.json
    eid = response.json["id"]
    assert response.json["role"] == "ORGANIZER"
    assert client.get(f"/api/v1/events/{eid}/membership", headers=actor).json["role"] == "ORGANIZER"


def test_uninvited_attendee_request_does_not_send_code_or_create_account(client, app):
    response = client.post("/api/v1/auth/otp/request", json={"email": "uninvited@example.com", "intent": "ATTENDEE"})
    assert response.status_code == 202
    assert "uninvited@example.com" not in app.extensions["messages"]
    with Session(app.extensions["engine"]) as database:
        assert database.scalar(select(func.count()).select_from(User)) == 0


def test_attendee_can_sign_in_only_after_organizer_adds_membership(client, app):
    owner = headers(login(client, app, "owner@example.com"))
    eid = client.post("/api/v1/events", headers=owner, json=event_body()).json["id"]
    imported = client.post(
        f"/api/v1/events/{eid}/attendees/import",
        headers=owner,
        json={"attendees": [{"name": "Guest", "email": "guest@example.com"}]},
    )
    assert imported.status_code == 201
    assert (
        client.post("/api/v1/auth/otp/request", json={"email": "guest@example.com", "intent": "ATTENDEE"}).status_code
        == 202
    )
    pair = client.post(
        "/api/v1/auth/otp/verify",
        json={"email": "guest@example.com", "code": app.extensions["messages"]["guest@example.com"]},
    ).json
    guest = headers(pair)
    assert client.get("/api/v1/events", headers=guest).json[0]["role"] == "ATTENDEE"
    assert client.post("/api/v1/events", headers=guest, json=event_body()).status_code == 403


def test_verified_organizer_signup_can_create_an_event(client, app):
    owner = headers(login(client, app, "owner@example.com"))
    event_id = client.post("/api/v1/events", headers=owner, json=event_body()).json["id"]
    imported = client.post(
        f"/api/v1/events/{event_id}/attendees/import",
        headers=owner,
        json={"attendees": [{"name": "Member", "email": "member@example.com"}]},
    )
    assert imported.status_code == 201
    attendee_request = client.post(
        "/api/v1/auth/otp/request",
        json={"email": "member@example.com", "intent": "ATTENDEE"},
    )
    assert attendee_request.status_code == 202
    attendee_verify = client.post(
        "/api/v1/auth/otp/verify",
        json={"email": "member@example.com", "code": app.extensions["messages"]["member@example.com"]},
    )
    assert attendee_verify.status_code == 200
    attendee = headers(attendee_verify.json)
    assert client.get("/api/v1/events", headers=attendee).json[0]["role"] == "ATTENDEE"
    assert client.post("/api/v1/events", headers=attendee, json=event_body()).status_code == 403

    signup_email = "new-organizer@example.com"
    response = client.post(
        "/api/v1/auth/otp/request",
        json={"email": signup_email, "intent": "ORGANIZER"},
    )
    assert response.status_code == 202
    pair = client.post(
        "/api/v1/auth/otp/verify",
        json={"email": signup_email, "code": app.extensions["messages"][signup_email]},
    )
    assert pair.status_code == 200
    organizer = headers(pair.json)
    assert client.get("/api/v1/me", headers=organizer).json["canCreateEvent"] is True
    assert client.post("/api/v1/events", headers=organizer, json=event_body()).status_code == 201


def test_roles_are_scoped_to_each_event_and_revocation_is_immediate(client, app):
    owner = headers(login(client, app, "owner@example.com"))
    first = client.post("/api/v1/events", headers=owner, json=event_body()).json["id"]
    client.post(
        f"/api/v1/events/{first}/attendees/import",
        headers=owner,
        json={"attendees": [{"name": "Guest", "email": "guest@example.com"}]},
    )
    guest = headers(login(client, app, "guest@example.com"))
    second = client.post("/api/v1/events", headers=guest, json=event_body()).json["id"]
    roles = {e["id"]: e["role"] for e in client.get("/api/v1/events", headers=guest).json}
    assert roles == {first: "ATTENDEE", second: "ORGANIZER"}
    assert client.put(f"/api/v1/events/{first}/seed", headers=guest, json={"seedArgb": "FF6750A4"}).status_code == 403
    with Session(app.extensions["engine"]) as database:
        user = database.scalar(select(User).where(User.email == "guest@example.com"))
        database.delete(database.get(Membership, (first, user.id)))
        database.commit()
    assert client.get(f"/api/v1/events/{first}/membership", headers=guest).status_code == 404
    assert client.get(f"/api/v1/events/{first}", headers=guest).status_code == 404
    assert client.get(f"/api/v1/events/{second}", headers=guest).status_code == 200


def test_retried_event_creation_does_not_duplicate_or_accept_changed_payload(client, app):
    actor = headers(login(client, app, "owner@example.com"))
    body = event_body()
    first = client.post("/api/v1/events", headers=actor, json=body)
    second = client.post("/api/v1/events", headers=actor, json=body)
    assert first.status_code == 201 and second.status_code == 200
    assert first.json["id"] == second.json["id"]
    assert client.post("/api/v1/events", headers=actor, json=dict(body, title="Different event")).status_code == 409
    outsider = headers(login(client, app, "outsider@example.com"))
    assert client.post("/api/v1/events", headers=outsider, json=body).status_code == 409
    with Session(app.extensions["engine"]) as database:
        assert database.scalar(select(func.count()).select_from(Event)) == 1


def test_duplicate_import_preserves_organizer_and_existing_name(client, app):
    actor = headers(login(client, app, "owner@example.com"))
    eid = client.post("/api/v1/events", headers=actor, json=event_body()).json["id"]
    payload = {"attendees": [{"name": "Changed", "email": "OWNER@example.com"}]}
    for _ in range(2):
        assert client.post(f"/api/v1/events/{eid}/attendees/import", headers=actor, json=payload).status_code == 201
    assert client.get(f"/api/v1/events/{eid}/membership", headers=actor).json["role"] == "ORGANIZER"
    with Session(app.extensions["engine"]) as database:
        assert database.scalar(select(func.count()).select_from(Membership)) == 1
        assert database.scalar(select(User)).name == "owner"


def test_event_creation_rate_limit_does_not_block_idempotent_retry(client, app):
    actor = headers(login(client, app, "owner@example.com"))
    original = event_body()
    assert client.post("/api/v1/events", headers=actor, json=original).status_code == 201
    for _ in range(4):
        assert client.post("/api/v1/events", headers=actor, json=event_body()).status_code == 201
    assert client.post("/api/v1/events", headers=actor, json=event_body()).status_code == 429
    assert client.post("/api/v1/events", headers=actor, json=original).status_code == 200


def test_event_and_organizer_membership_commit_together(client, app):
    actor = headers(login(client, app, "owner@example.com"))

    def fail_membership(*_):
        raise RuntimeError("simulated membership failure")

    sql_event.listen(Membership, "before_insert", fail_membership)
    try:
        assert client.post("/api/v1/events", headers=actor, json=event_body()).status_code == 500
    finally:
        sql_event.remove(Membership, "before_insert", fail_membership)
    with Session(app.extensions["engine"]) as database:
        assert database.scalar(select(func.count()).select_from(Event)) == 0
