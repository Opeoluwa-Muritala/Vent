# Vent

Vent is a Kotlin Multiplatform event companion for attendees, organizers, and
event staff. It is the KotlinConf KMP COMP project: one shared Compose client
for Android, iOS, and Web backed by a Flask API and Neon PostgreSQL.

## Product

- Attendees join invited events, browse sessions, choose seats, view a
  scrollable digital pass, and answer polls or quizzes.
- Organizers configure event dates and venue details, import attendees and
  agendas, create sessions and halls, design seating, and publish layouts.
- Staff verify attendee QR passes and admit attendees without access to event
  settings or provider credentials.
- Draft agenda and seating changes are saved locally first and synchronized
  when the online API is available.

## Demo APK

Download the current Android demo from the [Vent Demo release](https://github.com/Opeoluwa-Muritala/Vent/releases/tag/Vent):

[Download `vent-android-debug.apk`](https://github.com/Opeoluwa-Muritala/Vent/releases/download/Vent/vent-android-debug.apk)

The demo uses the configured online Vent backend. Install it on an Android 14+
or newer device, request an OTP with an invited email, and select an event.

## Architecture

```text
Compose Multiplatform client -- HTTPS JSON (/api/v1) --> Flask API
                                                               |
                                                               v
                                                        Neon PostgreSQL
                                                               ^
                                                               |
                                                   Flyway migrations (server/)
```

The active API is `backend/python`. It uses the existing Neon database and the
schema owned by Flyway migrations in `server`. Shared request/response types
live in `shared-api`; shared domain models live in `shared-domain`. The client
does not display raw backend URLs, response bodies, provider credentials, or
exception diagnostics.

## Repository layout

| Path | Purpose |
| --- | --- |
| `frontend/composeApp` | Shared Compose Multiplatform application |
| `frontend/androidApp` | Android application host |
| `frontend/iosApp` | SwiftUI host for the shared iOS framework |
| `backend/python` | Flask API and backend tests |
| `shared-api` | Serializable API contracts |
| `shared-domain` | Shared domain models |
| `server` | Ktor compatibility service and Flyway migrations |
| `docs` | Design, operations, API, and ticket-integration documentation |

## Requirements

- JDK 17 or newer
- Android SDK Platform 37 for Android builds
- Xcode and an iOS simulator for iOS builds
- Current Chrome, Edge, Firefox, or Safari for WebAssembly
- Python 3.13 for backend development

## Configure the online backend

Android and iOS use an HTTPS API origin. Set it before compiling:

```powershell
$env:VENT_MOBILE_BACKEND_URL = "https://your-api.example.com"
```

Alternatively, add this to the uncommitted `local.properties` file:

```properties
VENT_MOBILE_BACKEND_URL=https://your-api.example.com
```

The Web build uses `BACKEND_URL`. HTTP is accepted only for loopback local
development. The deployed health endpoint is `/api/v1/health` and should return
`{"status":"ok"}`. The Flask API requires a Neon `DATABASE_URL`, `JWT_SECRET`,
and configured `ALLOWED_ORIGINS`; see [backend setup](backend/python/README.md).

## Run Android

Connect an Android 14+ phone or start an API 34+ emulator:

```powershell
.\gradlew.bat :androidApp:installDebug
```

If OTP requests reach the server but the app does not advance, confirm the
build received `VENT_MOBILE_BACKEND_URL` or the matching `local.properties`
entry, then reinstall the app so the generated backend configuration is
refreshed.

## Run iOS

On macOS, build the shared simulator framework:

```sh
./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64
```

Embed `frontend/composeApp/build/bin/iosSimulatorArm64/debugFramework/VentKit.framework`
in the SwiftUI host and call `MainViewControllerKt.mainViewController()`.

## Run Web

```sh
BACKEND_URL=https://your-api.example.com \
  ./gradlew :composeApp:wasmJsBrowserDistribution
```

The distribution is written to
`frontend/composeApp/build/dist/wasmJs/productionExecutable/`. Browser login
requires credentialed CORS and an allowlisted frontend origin.

## Run the Flask API locally

```powershell
py -3.13 -m venv backend/python/.venv
backend/python/.venv/Scripts/python.exe -m pip install -r backend/python/requirements-dev.txt
Copy-Item backend/python/.env.example backend/python/.env
Set-Location backend/python
.venv/Scripts/python.exe -m flask --app wsgi:app run --host 127.0.0.1 --port 8000
```

Set `DATABASE_URL` to a TLS Neon connection string in `backend/python/.env`.
Flyway owns schema changes; do not run the retired Alembic migrations against
this database.

## Main flow

1. Verify an email with the OTP screen.
2. Organizers create or select an event and open Settings.
3. Configure dates, venue, agenda, attendees, halls, seats, polls, and quizzes.
4. Publish the seating layout after the setup checklist is ready.
5. Attendees open Pass and present the automatically generated QR code.
6. Staff verify the QR code or search by attendee name at the entrance.

When a third device signs in, the oldest active refresh session is revoked so
the newest verified device can continue. Existing access tokens from a revoked
session are rejected immediately by the API.

## Verification

Backend checks do not require Gradle:

```powershell
backend/python/.venv/Scripts/python.exe -m pytest backend/python/tests -q
backend/python/.venv/Scripts/python.exe -m ruff check --config backend/python/pyproject.toml backend/python
```

Do not commit generated build output, local SDK paths, credentials, or
`local.properties`. Do not modify production data during local development.

## Documentation

- [Backend setup and API workflow](backend/python/README.md)
- [Vent redesign and design tokens](docs/VENT_REDESIGN.md)
- [Event redesign guide](docs/EVENTS_REDESIGN.md)
- [Ticket provider requirement matrix](docs/TICKET_PROVIDER_REQUIREMENT_MATRIX.md)
- [Ticket provider operations](docs/TICKET_PROVIDER_OPERATIONS.md)
- [Image storage](docs/IMAGE_STORAGE.md)
- [Android UI testing](docs/ANDROID_UI_TESTING.md)
