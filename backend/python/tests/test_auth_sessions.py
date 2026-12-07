from datetime import datetime, timedelta, timezone

from conftest import login
from sqlalchemy import func, select
from sqlalchemy.orm import Session

from vent_backend.db import OtpCode, RefreshToken


def login_again(client, app, email):
    with Session(app.extensions["engine"]) as database:
        for row in database.scalars(select(OtpCode).where(OtpCode.email == email)):
            row.created_at = datetime.now(timezone.utc) - timedelta(seconds=31)
        database.commit()
    requested = client.post("/api/v1/auth/otp/request", json={"email": email, "intent": "ORGANIZER"})
    assert requested.status_code == 202
    return client.post(
        "/api/v1/auth/otp/verify",
        json={"email": email, "code": app.extensions["messages"][email]},
    )


def active_sessions(app, user_id):
    with Session(app.extensions["engine"]) as database:
        return database.scalar(
            select(func.count())
            .select_from(RefreshToken)
            .where(
                RefreshToken.user_id == user_id,
                RefreshToken.revoked_at.is_(None),
                RefreshToken.expires_at > datetime.now(timezone.utc),
            )
        )


def user_id(client, pair):
    return client.get("/api/v1/me", headers={"Authorization": "Bearer " + pair["accessToken"]}).json["id"]


def test_third_login_revokes_oldest_existing_session(client, app):
    first = login(client, app, "person@example.com")
    second = login_again(client, app, "person@example.com")

    third = login_again(client, app, "person@example.com")

    assert third.status_code == 200
    account_id = user_id(client, first)
    assert active_sessions(app, account_id) == 2
    assert client.get("/api/v1/me", headers={"Authorization": "Bearer " + first["accessToken"]}).status_code == 401
    assert client.get("/api/v1/me", headers={"Authorization": "Bearer " + second.json["accessToken"]}).status_code == 200
    assert client.get("/api/v1/me", headers={"Authorization": "Bearer " + third.json["accessToken"]}).status_code == 200


def test_refresh_rotation_keeps_one_session_and_logout_releases_its_slot(client, app):
    first = login(client, app, "person@example.com")
    second = login_again(client, app, "person@example.com")

    rotated = client.post("/api/v1/auth/refresh", json={"refreshToken": first["refreshToken"]})
    assert rotated.status_code == 200
    account_id = user_id(client, first)
    assert active_sessions(app, account_id) == 2

    headers = {"Authorization": "Bearer " + second.json["accessToken"]}
    assert client.post("/api/v1/auth/logout", headers=headers).status_code == 204
    assert active_sessions(app, account_id) == 1

    third = login_again(client, app, "person@example.com")
    assert third.status_code == 200
    assert active_sessions(app, account_id) == 2


def test_expired_session_does_not_count_toward_limit(client, app):
    first = login(client, app, "person@example.com")
    second = login_again(client, app, "person@example.com")
    account_id = user_id(client, first)
    with Session(app.extensions["engine"]) as database:
        first_row = database.scalar(select(RefreshToken).where(RefreshToken.user_id == account_id))
        first_row.expires_at = datetime.now(timezone.utc) - timedelta(seconds=1)
        database.commit()

    third = login_again(client, app, "person@example.com")

    assert third.status_code == 200
    assert active_sessions(app, account_id) == 2
    assert client.get("/api/v1/me", headers={"Authorization": "Bearer " + second.json["accessToken"]}).status_code == 200

