from conftest import login
from test_events import setup_event

from vent_backend.db import Membership


def staff_headers(client, app, eid):
    imported = client.post(f"/api/v1/events/{eid}/attendees/import", json={"attendees": [
        {"name": "Staff", "email": "staff@example.com"}
    ]}, headers=app.config["TEST_ORGANIZER"]).json[0]
    with app.test_request_context():
        # Test setup creates a staff membership; attendee import cannot grant it.
        from sqlalchemy.orm import Session
        with Session(app.extensions["engine"]) as session:
            member = session.get(Membership, (eid, imported["id"]))
            member.role = "STAFF"
            session.commit()
    pair = login(client, app, "staff@example.com")
    return {"Authorization": "Bearer " + pair["accessToken"]}


def test_staff_checkin_is_verified_idempotent_and_isolated(client, app, organizer):
    eid, _, sid = setup_event(client, organizer)
    guest_id = client.post(f"/api/v1/events/{eid}/attendees/import", headers=organizer,
                           json={"attendees": [{"name": "Guest", "email": "guest@example.com"}]}).json[0]["id"]
    preview = client.post(f"/api/v1/sessions/{sid}/assignments/preview", headers=organizer,
                          json={"attendeeIds": [guest_id]}).json
    assert client.post(f"/api/v1/sessions/{sid}/assignments/commit", headers=organizer,
                       json={key: preview[key] for key in ("previewId", "baseVersion")}).status_code == 204
    guest = {"Authorization": "Bearer " + login(client, app, "guest@example.com")["accessToken"]}
    token = client.get(f"/api/v1/events/{eid}/pass", headers=guest).json["token"]
    app.config["TEST_ORGANIZER"] = organizer
    staff = staff_headers(client, app, eid)
    assert client.get(f"/api/v1/events/{eid}/membership", headers=staff).json["role"] == "STAFF"
    assert client.get(f"/api/v1/events/{eid}/attendees", headers=staff).status_code == 200
    path = f"/api/v1/sessions/{sid}/checkin/staff"
    assert client.post(path, headers=staff, json={"token": "invalid"}).status_code in (400, 401)
    assert client.post(path, headers=guest, json={"token": token}).status_code == 403
    first = client.post(path, headers=staff, json={"token": token})
    assert first.status_code == 200, first.json
    assert first.json["pointsAwarded"] == 10
    assert client.post(path, headers=staff, json={"attendeeId": guest_id}).json["pointsAwarded"] == 0
    for action in ("phase", "assignments/preview"):
        assert client.post(f"/api/v1/sessions/{sid}/{action}", headers=staff, json={}).status_code == 403
    for feature in ("quests", "wrapped/me", "occupancy"):
        assert client.get(f"/api/v1/events/{eid}/{feature}", headers=staff).status_code == 403
    assert client.post(f"/api/v1/events/{eid}/attendees/import", headers=staff, json={}).status_code == 403
    assert client.post(f"/api/v1/sessions/{sid}/phase", headers=organizer, json={"phase": "ENDED"}).status_code == 200
    assert client.get(f"/api/v1/events/{eid}", headers=organizer).json["sessions"][0]["phase"] == "ENDED"
    assert client.post(path, headers=staff, json={"token": token}).status_code == 409


def test_draft_layout_does_not_publish_and_attendee_metadata_roundtrips(client, organizer):
    eid, hid, _ = setup_event(client, organizer)
    payload = {"attendees": [{"name": "Guest", "email": "guest@example.com", "group": "Team", "needsAccessible": True}]}
    assert client.post(f"/api/v1/events/{eid}/attendees/import", headers=organizer, json=payload).status_code == 201
    attendee = client.get(f"/api/v1/events/{eid}/attendees", headers=organizer).json[0]
    assert attendee["group"] == "Team" and attendee["needsAccessible"] is True
    hall = client.get(f"/api/v1/halls/{hid}", headers=organizer).json
    layout = {key: hall[key] for key in ("width", "height", "seats", "elements")}
    layout["seats"][0]["type"] = "ACCESSIBLE"
    assert client.post(f"/api/v1/halls/{hid}/draft", headers=organizer, json=layout).status_code == 204
    assert client.get(f"/api/v1/halls/{hid}/draft", headers=organizer).json["seats"][0]["type"] == "ACCESSIBLE"
    assert client.get(f"/api/v1/halls/{hid}/draft", headers=organizer).json["layoutPublished"] is False
    assert client.get(f"/api/v1/halls/{hid}", headers=organizer).json["seats"][0]["type"] == "STANDARD"
    assert client.post(f"/api/v1/halls/{hid}/layout", headers=organizer, json=layout).status_code == 204
    assert client.get(f"/api/v1/halls/{hid}", headers=organizer).json["seats"][0]["type"] == "ACCESSIBLE"
    assert client.get(f"/api/v1/halls/{hid}/draft", headers=organizer).json["layoutPublished"] is True


def test_poll_pause_resume_and_close_are_persisted_and_enforced(client, app, organizer):
    eid, _, sid = setup_event(client, organizer)
    client.post(f"/api/v1/events/{eid}/attendees/import", headers=organizer,
                json={"attendees": [{"name": "Guest", "email": "guest@example.com"}]})
    guest = {"Authorization": "Bearer " + login(client, app, "guest@example.com")["accessToken"]}
    poll = client.post(f"/api/v1/sessions/{sid}/polls", headers=organizer,
                       json={"question": "Choose one", "options": ["A", "B"]}).json["id"]
    status_path = f"/api/v1/polls/{poll}/status"
    assert client.post(status_path, headers=guest, json={"status": "PAUSED"}).status_code == 403
    assert client.post(status_path, headers=organizer, json={"status": "PAUSED"}).status_code == 204
    assert client.get(f"/api/v1/sessions/{sid}/polls", headers=guest).json[0]["status"] == "PAUSED"
    assert client.post(f"/api/v1/polls/{poll}/answer", headers=guest, json={"optionIndex": 0}).status_code == 409
    assert client.post(status_path, headers=organizer, json={"status": "OPEN"}).status_code == 204
    assert client.post(f"/api/v1/polls/{poll}/answer", headers=guest, json={"optionIndex": 1}).status_code == 204
    assert client.get(f"/api/v1/polls/{poll}/results", headers=guest).json["counts"] == [0, 1]
    assert client.post(status_path, headers=organizer, json={"status": "CLOSED"}).status_code == 204
    assert client.post(status_path, headers=organizer, json={"status": "OPEN"}).status_code == 409


def test_session_creation_preserves_speaker_and_custom_checkin_window(client, organizer):
    eid, hid, _ = setup_event(client, organizer)
    original = client.get(f"/api/v1/events/{eid}", headers=organizer).json["sessions"][0]
    payload = {key: original[key] for key in (
        "eventId", "hallId", "title", "startsAt", "endsAt", "checkInOpensAt", "checkInClosesAt"
    )}
    payload.update(title="Afternoon talk", speaker="Invited speaker")
    created = client.post("/api/v1/sessions", headers=organizer, json=payload)
    assert created.status_code == 201, created.json
    saved = next(s for s in client.get(f"/api/v1/events/{eid}", headers=organizer).json["sessions"]
                 if s["id"] == created.json["id"])
    assert saved["hallId"] == hid
    assert saved["speaker"] == "Invited speaker"
    assert saved["checkInOpensAt"] == original["checkInOpensAt"]
    assert saved["checkInClosesAt"] == original["checkInClosesAt"]
