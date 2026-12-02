# Vent Flask backend

Python 3.13 API in `backend/python/`, backed by the **same Neon database and
Flyway-managed tables as Ktor**. It uses the existing `users`, `user_roles`,
`events`, `sessions`, `seats`, `bookings`, `polls`, `quests`, `otp_codes`,
`refresh_tokens`, `user_preferences`, and `event_images` rows directly. UUIDs
and existing account roles are preserved. Application startup never creates,
copies, clears, or reseeds domain data. Routes use the camelCase contracts in
`shared-api/`.

## Setup on Windows

From the repository root:

```powershell
py -3.13 -m venv backend/python/.venv
backend/python/.venv/Scripts/python.exe -m pip install -r backend/python/requirements-dev.txt
Copy-Item backend/python/.env.example backend/python/.env
```

Edit `backend/python/.env`:

- Set `DATABASE_URL` to your Neon connection string. Keep `sslmode=require` or stricter and `channel_binding=require` from the Neon console. Both pooled and direct Neon URLs are supported. Use a direct connection for migration administration when possible.
- Set `JWT_SECRET` to the same signing secret used by Ktor (32+ characters).
  `SECRET_KEY` is accepted as a fallback for existing Flask deployments. Matching
  secrets let the APIs share OTP hashes, JWT validation and signed passes.
- Organizer signup is open after email OTP verification. Send `{email, intent: "ORGANIZER"}` to request an organizer signup code; ordinary attendee sign-in uses `{email}` and only sends a code to an existing account. Verifying organizer intent creates an account without granting any event membership. The verified user receives `ORGANIZER` only for events they create. Attendees must be imported by an event organizer; a user's role is scoped to each event.
- Set `ALLOWED_ORIGINS` to comma-separated browser origins. Native clients use bearer tokens without an Origin header.
- `EMAIL_SERVICE_URL` defaults to `https://emailope.vercel.app/`, matching FieldCRM. The server POSTs JSON `{to, subject, text, html}` with a 15-second timeout. **No email token or Authorization header is used.** Redirects are rejected, and failed delivery returns 503. Codes are never logged or returned by the API.

Use the existing database managed by the Ktor/Flyway deployment, then start the
API from its folder:

```powershell
Set-Location backend/python
.venv/Scripts/python.exe -m flask --app wsgi:app run --host 127.0.0.1 --port 8000
```

For deployment, set environment variables through your host and use a production WSGI server behind HTTPS:

```powershell
.venv/Scripts/waitress-serve.exe --host=0.0.0.0 --port=8000 wsgi:app
```

Flyway migrations in `server/src/main/resources/db/migration` own the shared
schema. The old Alembic private-schema migrations are retired and blocked from
running. Do not run `alembic upgrade head` or `alembic downgrade` against this
project. Any old `vent_py_*` tables are unused; no cleanup or data deletion is
performed automatically.

## Vercel deployment

Set the Vercel project's **Root Directory** to `backend/python` and use the
**Flask** framework preset. `pyproject.toml` declares every runtime dependency,
including `python-dotenv`, selects Python 3.13, and specifies `wsgi:app` as the
entrypoint. `requirements.txt` remains available for pip-based local/Railway
installs. Keep their runtime dependency lists synchronized.

After updating the project settings, redeploy the latest commit with the build
cache disabled if a previous deployment omitted dependencies. A runtime
`ModuleNotFoundError: No module named 'dotenv'` means dependency installation
failed or the wrong deployment root/manifest was used; SQL changes cannot fix
that import error.

Set `JWT_SECRET` (the Ktor signing secret), `DATABASE_URL` (the same Neon project,
branch and database, with TLS), and
`ALLOWED_ORIGINS=https://vent.up.railway.app` in Vercel's production environment.
Preserve any other browser origins as a comma-separated list. Existing Ktor
users and event memberships are immediately available to Flask after deployment.
No new accounts or duplicate event tables need to be created.

Verify `GET /api/v1/health` returns 200, then check the browser's
`OPTIONS /api/v1/auth/otp/request` before testing email delivery. Do not disable
authentication or allow all origins to work around a function startup failure.

## API workflow

All paths below begin with `/api/v1`. Authenticated calls require `Authorization: Bearer <accessToken>`. Native clients receive a rotating refresh token in the response body and must store it in platform-secure storage. For an exact allowlisted browser origin, the API places the refresh token in an `HttpOnly`, `Secure`, `SameSite=None` cookie scoped to `/api/v1/auth/refresh`; the JSON response omits the token and CORS allows credentials only for configured origins. Browser clients must use credentialed fetch requests. Third-party-cookie restrictions can prevent browser persistence across unrelated frontend/API sites; use a same-site custom domain or reverse proxy for dependable browser sessions.

1. `POST /auth/otp/request` with `{email}`; organizer signup requests use `{email, intent: "ORGANIZER"}`. `POST /auth/otp/verify` with `{email, code}` verifies the email. Only a verified organizer signup can create a new event. Attendee sign-in can create no account unless the address has been invited to an event. OTPs expire after ten minutes, allow five attempts, and have a 30-second resend delay. Requests are limited per remote IP in the database. Configure your edge's rate limits too, particularly when your proxy shares one remote IP across users.
2. `POST /auth/refresh` with `{refreshToken}` rotates the refresh token and revokes the old session. Access tokens last 15 minutes; refresh sessions last 30 days. `POST /auth/logout` revokes the current session immediately.
3. A user who completed verified organizer signup creates an event with `POST /events` using `{title, startsAt, endsAt, seedArgb, requestId}`. Times require timezone-bearing ISO-8601 strings; `seedArgb` is eight hexadecimal digits. A UUID `requestId` makes retries safe. Event creation atomically adds the creator's organizer membership, is limited to five new events per hour, and does not change their roles in other events. Optional HTTPS `coverImageUrl` is validated but image hosting is external.
4. `POST /events/{id}/attendees/import` accepts `{attendees: [{name, email}]}` (up to 500). It creates missing accounts and event memberships. `GET /events/{id}/attendees` lists members for organizers/staff. Role administration is intentionally restricted to trusted database administration.
5. `POST /events/{id}/halls` accepts `{name, width, height, seats, elements}`. Layout fields follow `HallDto`/`SeatDto`. `GET /halls/{id}` reads it; `POST /halls/{id}/layout` saves `{width, height, seats, elements}`. Existing bookings prevent layout replacement.
6. `POST /sessions` accepts `CreateSessionRequest`. The hall must belong to the same event. `GET /events` and `GET /events/{id}` return event schedules. `PUT /events/{id}/seed` accepts `{seedArgb}`.
7. `POST /sessions/{id}/assignments/preview` accepts `{attendeeIds}`; commit its `{previewId, baseVersion}` at `/assignments/commit`. Previews expire after five minutes, belong to their organizer and session, and stale versions return 409. Per-session row locks and booking uniqueness prevent duplicate seats. `GET /sessions/{id}/seats?since=...` returns authoritative snapshots; matching versions return no seats. `POST /sessions/{id}/seats/{seatId}/unassign` releases an unchecked booking.
8. Organizers/staff obtain short-lived screen codes at `GET /sessions/{id}/checkin-codes/current`. Organizers rotate printed codes at `POST /sessions/{id}/printed-code/rotate`; rotation invalidates old printed codes. Attendees call `POST /sessions/{id}/checkin` with `{token, deviceId, clientTimestamp}`. Assigned seats and the server check-in window are enforced. Repeated check-in awards zero additional points. Staff may use `/checkin/manual` with a database booking UUID as `{bookingCode}`.
9. `GET /events/{id}/pass` returns a five-minute event pass. Staff verify it at `POST /events/{id}/passes/verify` with `{token}`. Passes and check-in codes are separate token purposes and are not interchangeable.
10. `GET/POST /sessions/{id}/polls`, `POST /polls/{id}/answer`, `POST /polls/{id}/close`, and `GET /polls/{id}/results` manage polls. Answers are unique per user and poll. Closed polls reject votes.
11. `GET/POST /events/{id}/quests` supports `SESSIONS_CHECKED_IN` and `POLLS_ANSWERED`. Create with `{type, target, points, badgeId}`. Progress, badges, leaderboard, wrapped cards, and occupancy derive from persistent attendance and votes. `GET /events/{id}/leaderboard`, `GET /events/{id}/wrapped/me`, `POST /events/{id}/wrapped/generate`, and `GET /events/{id}/occupancy` expose them. Wrapped data is computed live; generate persists earned quest awards and returns 202.
12. `GET /me`, `GET/PUT /me/preferences`, and `GET /health` provide role, preferences, and database readiness.

## Verify

From the repository root (no Gradle required):

```powershell
backend/python/.venv/Scripts/python.exe -m pytest backend/python/tests -q
backend/python/.venv/Scripts/python.exe -m ruff check --config backend/python/pyproject.toml backend/python
backend/python/.venv/Scripts/python.exe -m ruff format --check --config backend/python/pyproject.toml backend/python
```

Tests use isolated SQLite databases and a fake email sender; they never send
real emails or require Neon credentials. Shared-schema regression tests insert
relational rows directly and verify existing identities, roles, events, seating,
OTP hashes and refresh tokens. PostgreSQL-specific concurrency behavior still
needs a staging Neon check. Private event/speaker images use the shared
`event_images` table and Neon S3; see `docs/IMAGE_STORAGE.md`. Push notifications,
background jobs and live seating subscriptions are not implemented in this
backend; seat updates use snapshot polling.

References: [Flask application factories](https://flask.palletsprojects.com/en/stable/patterns/appfactories/), [Neon connection pooling](https://neon.com/docs/connect/connection-pooling), [SQLAlchemy PostgreSQL connections](https://docs.sqlalchemy.org/en/20/dialects/postgresql.html).
