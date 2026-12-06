import pytest

import vent_backend
from vent_backend import create_app
from vent_backend.db import Base


def test_requires_secret_and_postgres_tls():
    with pytest.raises(ValueError, match="SECRET_KEY"):
        create_app({"SECRET_KEY": "short"})
    with pytest.raises(ValueError, match="TLS"):
        create_app({"SECRET_KEY": "x" * 64, "DATABASE_URL": "postgresql://user:pass@localhost/test"})
    with pytest.raises(ValueError, match="PostgreSQL"):
        create_app({"SECRET_KEY": "x" * 64, "DATABASE_URL": "sqlite://"})


def test_wsgi_entrypoint_starts_and_answers_browser_preflight(app, monkeypatch):
    import runpy
    from pathlib import Path

    monkeypatch.setattr(vent_backend, "create_app", lambda: app)
    entrypoint = runpy.run_path(str(Path(__file__).resolve().parents[1] / "wsgi.py"))
    response = (
        entrypoint["app"]
        .test_client()
        .options(
            "/api/v1/auth/otp/request",
            headers={
                "Origin": "http://localhost:8080",
                "Access-Control-Request-Method": "POST",
                "Access-Control-Request-Headers": "Content-Type",
            },
        )
    )
    assert response.status_code == 200
    assert response.headers["Access-Control-Allow-Origin"] == "http://localhost:8080"


def test_models_include_shared_and_ticket_integration_tables():
    expected = {
        "users",
        "events",
        "user_roles",
        "otp_codes",
        "refresh_tokens",
        "user_preferences",
        "sessions",
        "session_secrets",
        "halls",
        "seats",
        "hall_elements",
        "bookings",
        "polls",
        "poll_answers",
        "quests",
        "quest_completions",
        "badges",
        "audit_log",
        "points_ledger",
        "event_images",
        "event_tickets",
        "ticket_sources",
        "import_previews",
        "provider_connections",
        "integration_jobs",
        "sync_runs",
        "event_admissions",
        "staff_invitations",
        "event_setup",
        "session_metadata",
        "wrapped_generation",
    }
    assert set(Base.metadata.tables) == expected
    assert not any(name.startswith("vent_py_") for name in Base.metadata.tables)
