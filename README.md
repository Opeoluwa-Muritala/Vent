# Vent

Ticket integration work retains Flask, Neon Postgres, and Flyway-managed SQL migrations. Verification for this work excludes Gradle commands; deployment and pushes are outside its scope.

Reference artifacts: [requirement matrix](docs/TICKET_PROVIDER_REQUIREMENT_MATRIX.md) and [operations guide](docs/TICKET_PROVIDER_OPERATIONS.md). The working plan, sprint log, and source PDF remain local review artifacts.

Vent is a Kotlin Multiplatform conference companion for attendees, organizers, and event staff. Attendees browse sessions, manage their pass, choose seats, and join event activities. Organizers create events, invite attendees, manage schedules and seating, and run event operations.

## Screenshots

The images below are reference artboards captured from the supplied redesign bundle. They describe the target UI; they are not screenshots of a freshly built app. The redesign includes attendee and organizer flows across phone and desktop layouts.

| Login on mobile | Organizer attendee list on mobile | Organizer attendee list on desktop |
| --- | --- | --- |
| ![Vent login redesign reference](docs/images/login-reference-mobile.png) | ![Vent organizer attendee list mobile reference](docs/images/attendees-reference-mobile.png) | ![Vent organizer attendee list desktop reference](docs/images/attendees-reference-desktop.png) |

### Actual app capture

This is a screenshot captured directly from the installed Vent Android app on the connected device on 2026-12-02. It is separate from the reference artboards above. A deployed web capture is not included yet.

![Vent Android login screen captured from the running app](docs/images/actual/android-login.png)

The full screen inventory, design tokens, and adaptive layout notes are in [the redesign implementation guide](docs/VENT_REDESIGN.md).

## Platforms and features

| Platform | UI | Authentication persistence | API |
| --- | --- | --- | --- |
| Android | Compose Multiplatform | Refresh token encrypted with Android Keystore | `https://vent-zeta-dun.vercel.app` by default |
| iOS | Compose Multiplatform framework hosted by SwiftUI | Refresh token in Keychain | `https://vent-zeta-dun.vercel.app` |
| Web | Kotlin/Wasm | HttpOnly refresh cookie, when the browser accepts the configured cross-site cookie | `https://vent-zeta-dun.vercel.app` by default |

Access tokens are short-lived. The API rotates refresh tokens and invalidates each replaced token. Sign out revokes the current refresh session. Organizer signup is email-verified; organizer permissions are scoped to events they create. An organizer can add attendees to an event by email or CSV. The app loads that attendee list from the API, and attendees must be invited before they can sign in to the event.

## Requirements

- JDK 17 or newer supported by the committed Gradle and Android Gradle Plugin versions. Gradle uses `JAVA_HOME` or `PATH`; the project does not pin a single JDK release.
- Android SDK Platform 37 for Android builds.
- Xcode and an iOS simulator for the iOS framework target.
- A current Chrome, Edge, Firefox, or Safari browser for the WebAssembly target.

Clone the repository and use the included Gradle wrapper:

```sh
git clone https://github.com/Opeoluwa-Muritala/Vent.git
cd Vent
```

Windows PowerShell uses `.gradlew.bat`; macOS and Linux use `./gradlew`.

## Run on Android

Connect an Android 14 or newer device or start an API 34 or newer emulator, then run:

```powershell
.\gradlew.bat :androidApp:installDebug
```

The Android client uses the production API URL by default. To point a development build at another HTTPS API origin, set `VENT_MOBILE_BACKEND_URL` in Gradle properties or the environment. A loopback HTTP URL is accepted only for local development.

## Run on iOS

On macOS, link the simulator framework:

```sh
./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64
```

Add `frontend/composeApp/build/bin/iosSimulatorArm64/debugFramework/VentKit.framework` to a SwiftUI host target and call `MainViewControllerKt.mainViewController()` from a `UIViewControllerRepresentable`. The iOS API client targets the production API URL above.

## Run on Web

To create the production WebAssembly distribution:

```sh
./gradlew :composeApp:wasmJsBrowserDistribution
```

The generated static site is in `frontend/composeApp/build/dist/wasmJs/productionExecutable/`. Set `BACKEND_URL` at build time to use another HTTPS API origin. For browser login persistence, the API must allow the exact frontend origin and return credentialed CORS headers. Browser third-party-cookie policies may block persistence while the frontend and API use unrelated domains; a same-site custom domain or reverse proxy avoids that restriction.

## Sign in and try the main flows

1. Enter an email address and request a one-time code. Attendee sign-in requires an account and event membership in the API database.
2. To start an event as an organizer, select **Organizer? Sign up**, verify the email code, and create an event. The backend grants organizer membership to that event.
3. In the organizer event, open attendee management and add email addresses or import a CSV. This calls `POST /api/v1/events/{eventId}/attendees/import`; the attendee list comes from `GET /api/v1/events/{eventId}/attendees`.
4. An invited attendee requests a code using the same email, verifies it, and joins the event. The organizer cannot grant organizer privileges to an attendee through the import endpoint.

The backend uses the existing Neon/Ktor PostgreSQL schema. It does not create a separate Python user or event database. See [backend deployment and API notes](backend/python/README.md) for the Vercel environment variables and endpoint details.

## How the app is built

The client is Kotlin Multiplatform: Compose screens and API contracts are shared, while Android Keystore, iOS Keychain, and browser cookie handling stay in platform source sets. The Flask API uses the same Neon PostgreSQL tables as the Ktor/Flyway service. It does not keep a separate demo account database.

## Project structure

- `frontend/composeApp/src/commonMain/`: shared Compose screens, navigation, authentication state, and API client.
- `frontend/composeApp/src/androidMain/`, `iosMain/`, and `wasmJsMain/`: platform storage and API setup.
- `frontend/androidApp/`: Android app host.
- `backend/python/`: Vercel/Railway Flask API using the shared database schema.
- `server/`: Ktor server and Flyway migrations for the same database contract.
- `shared-api/` and `shared-domain/`: serializable API types and shared domain models.
- `docs/VENT_REDESIGN.md`: design tokens, screen inventory, and adaptive layout notes.

## Verification

Backend checks can be run from the repository root:

```sh
python -m pytest backend/python/tests
```

See [the GitHub Actions workflow](.github/workflows/ci.yml) for the project's configured CI tasks.

Android instrumented Compose UI journey instructions are in [Android UI testing](docs/ANDROID_UI_TESTING.md). The current test uses a fake API and does not send real OTP email or write production data.
