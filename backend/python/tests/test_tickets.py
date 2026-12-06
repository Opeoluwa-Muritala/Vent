from datetime import datetime, timedelta, timezone

from conftest import login


def seed(app, client):
    app.config["TICKET_IDENTITY_ENABLED"] = True
    owner_pair = login(client, app, "ticket-owner@example.com")
    owner = {"Authorization": "Bearer " + owner_pair["accessToken"]}
    now = datetime.now(timezone.utc)
    response = client.post("/api/v1/events", headers=owner, json={
        "title": "Ticket Summit", "startsAt": now.isoformat(),
        "endsAt": (now + timedelta(days=1)).isoformat(), "seedArgb": "FF1D3FB8",
    })
    assert response.status_code == 201
    return response.json["id"], owner


def verify(client, app, address):
    assert client.post("/api/v1/auth/otp/request", json={"email": address}).status_code == 202
    response = client.post("/api/v1/auth/otp/verify", json={
        "email": address, "code": app.extensions["messages"][address],
    })
    assert response.status_code == 200, response.json
    return {"Authorization": "Bearer " + response.json["accessToken"]}


def test_tickets_remain_distinct_and_link_after_verified_email(client, app):
    event_id, owner = seed(app, client)
    first = client.post(f"/api/v1/events/{event_id}/tickets", headers=owner,
                        json={"holderName": "Guest", "holderEmail": " Guest@Example.COM "}).json
    second = client.post(f"/api/v1/events/{event_id}/tickets", headers=owner,
                         json={"holderName": "Guest 2", "holderEmail": "guest@example.com"}).json
    missing = client.post(f"/api/v1/events/{event_id}/tickets", headers=owner,
                          json={"holderName": "Needs email"}).json
    assert first["id"] != second["id"] and first["holderEmail"] == "guest@example.com"
    assert missing["needsEmail"] and missing["userId"] is None
    guest = verify(client, app, "guest@example.com")
    owned = client.get("/api/v1/me/tickets", headers=guest)
    assert {row["id"] for row in owned.json} == {first["id"], second["id"]}
    assert client.get(f"/api/v1/events/{event_id}/tickets", headers=guest).status_code == 404


def test_holder_assignment_requires_revision_and_releases_old_link(client, app):
    event_id, owner = seed(app, client)
    ticket = client.post(f"/api/v1/events/{event_id}/tickets", headers=owner,
                         json={"holderName": "Guest", "holderEmail": "guest@example.com"}).json
    guest = verify(client, app, "guest@example.com")
    path = f"/api/v1/events/{event_id}/tickets/{ticket['id']}/holder"
    changed = client.put(path, headers=owner, json={
        "holderName": "New holder", "holderEmail": "new@example.com", "revision": 1,
    })
    assert changed.status_code == 200 and changed.json["revision"] == 2
    assert client.get("/api/v1/me/tickets", headers=guest).json == []
    assert client.put(path, headers=owner, json={
        "holderName": "Stale", "holderEmail": None, "revision": 1,
    }).status_code == 409


def test_ticket_capability_is_off_by_default(client, organizer):
    assert client.get("/api/v1/me/tickets", headers=organizer).status_code == 404
