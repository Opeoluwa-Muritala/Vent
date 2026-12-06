import base64
import io

import pytest
from conftest import login
from PIL import Image
from sqlalchemy import select
from test_events import setup_event

from vent_backend.db import EventImage


class FakeStorage:
    def __init__(self):
        self.objects = {}
        self.signings = []

    def put_object(self, **values):
        assert values["Bucket"] == "assets"
        assert values["ContentType"] == "image/jpeg"
        self.objects[values["Key"]] = values["Body"]

    def generate_presigned_url(self, operation, Params, ExpiresIn):
        assert operation == "get_object"
        assert ExpiresIn == 3600
        self.signings.append(Params["Key"])
        return "https://test.storage.neon.tech/assets/" + Params["Key"] + "?signed=test"


@pytest.fixture
def media(app):
    fake = FakeStorage()
    app.config["IMAGE_STORAGE"] = fake
    return fake


def photo():
    output = io.BytesIO()
    Image.new("RGB", (20, 10), "blue").save(output, format="PNG")
    return base64.b64encode(output.getvalue() + b"untrusted-appended-content").decode()


def test_cover_and_speaker_uploads_persist_keys_and_return_fresh_urls(client, app, organizer, media):
    eid, _, sid = setup_event(client, organizer)
    for target in ("cover", f"speakers/{sid}"):
        response = client.post(f"/api/v1/events/{eid}/images/{target}", headers=organizer, json={"image": photo()})
        assert response.status_code == 201, response.json
        key = response.json["objectKey"]
        assert key.startswith(f"events/{eid}/") and key.endswith(".jpg")
        assert media.objects[key].startswith(b"\xff\xd8\xff")
        assert b"untrusted-appended-content" not in media.objects[key]
    response = client.get(f"/api/v1/events/{eid}/images", headers=organizer)
    assert response.status_code == 200
    assert response.json["cover"]["expiresInSeconds"] == 3600
    assert response.json["speakers"][0]["sessionId"] == sid
    assert len(media.signings) == 4
    with app.extensions["engine"].connect() as connection:
        keys = connection.execute(select(EventImage.object_key)).scalars().all()
        assert len(keys) == 2
        assert all("signed=" not in key for key in keys)


@pytest.mark.parametrize(
    "image", ["not base64!", "A" * 180001, None, base64.b64encode(b"<svg onload='bad()'/>").decode()]
)
def test_invalid_uploads_never_reach_storage(client, organizer, media, image):
    eid, _, _ = setup_event(client, organizer)
    response = client.post(f"/api/v1/events/{eid}/images/cover", headers=organizer, json={"image": image})
    assert response.status_code == 400
    assert media.objects == {}


def test_authentication_event_membership_and_organizer_role_are_required(client, app, organizer, media):
    eid, _, _ = setup_event(client, organizer)
    path = f"/api/v1/events/{eid}/images"
    assert client.post(path + "/cover", json={"image": photo()}).status_code == 401
    pair = login(client, app, "guest@example.com")
    guest = {"Authorization": "Bearer " + pair["accessToken"]}
    assert client.get(path, headers=guest).status_code == 404
    client.post(
        f"/api/v1/events/{eid}/attendees/import",
        headers=organizer,
        json={"attendees": [{"name": "Guest", "email": "guest@example.com"}]},
    )
    assert client.get(path, headers=guest).status_code == 200
    assert client.post(path + "/cover", headers=guest, json={"image": photo()}).status_code == 403
    assert media.objects == {}


def test_speaker_session_must_belong_to_the_event(client, organizer, media):
    eid, _, _ = setup_event(client, organizer)
    _, _, other_session = setup_event(client, organizer)
    result = client.post(
        f"/api/v1/events/{eid}/images/speakers/{other_session}", headers=organizer, json={"image": photo()}
    )
    assert result.status_code == 404
    assert media.objects == {}


def test_storage_failure_does_not_publish_a_reference(client, app, organizer, media, monkeypatch):
    eid, _, _ = setup_event(client, organizer)

    def unavailable(**_):
        raise RuntimeError("storage unavailable")

    monkeypatch.setattr(media, "put_object", unavailable)
    result = client.post(f"/api/v1/events/{eid}/images/cover", headers=organizer, json={"image": photo()})
    assert result.status_code == 500
    assert client.get(f"/api/v1/events/{eid}/images", headers=organizer).json == {"cover": None, "speakers": []}


def test_replacing_cover_updates_one_reference(client, organizer, media):
    eid, _, _ = setup_event(client, organizer)
    path = f"/api/v1/events/{eid}/images/cover"
    first = client.post(path, headers=organizer, json={"image": photo()}).json
    second = client.post(path, headers=organizer, json={"image": photo()}).json
    assert first["objectKey"] != second["objectKey"]
    result = client.get(f"/api/v1/events/{eid}/images", headers=organizer).json
    assert result["cover"]["objectKey"] == second["objectKey"]
