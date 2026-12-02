# Android UI testing

`VentUserJourneyTest` is an instrumented Compose UI test. It enters an attendee email, requests a fake one-time code, verifies it, opens attendee tabs, scrolls Schedule and Quests, visits Wrapped and the pass directions, and returns to the pass. Its `JourneyApi` and `JourneyStore` are in-memory fakes; it does not contact the production API or create production records.

## Run the UI journey

1. Install Android SDK Platform 37 and connect an Android 14+ device or start an API 34+ emulator.
2. From the repository root, run:

   ```powershell
   .\gradlew.bat :androidApp:connectedDebugAndroidTest
   ```

3. Read the report at `frontend/androidApp/build/reports/androidTests/connected/debug/index.html`.

The test source is `frontend/androidApp/src/androidTest/kotlin/app/vent/VentUserJourneyTest.kt`. The API override is a test seam on `VentApp`; the regular Android entry point still constructs the production API client.

## Run the deployed web journey with Playwright

The browser journey lives in `frontend/web-tests`. It uses the live deployed app and a real OTP, visits attendee tabs, scrolls Schedule and Quests, opens Wrapped and the pass directions, then calls the API logout endpoint in a `finally` block to release the test session.

```powershell
Set-Location frontend/web-tests
npm install
npx playwright install chromium
$env:VENT_TEST_EMAIL = "the-attendee-email-you-can-access"
$env:VENT_TEST_OTP = "the-current-six-digit-code"
# Set this only if the account belongs to multiple events:
# $env:VENT_TEST_EVENT = "the-exact-event-title"
npm test
```

The defaults are `https://vent.up.railway.app` for the web app and `https://vent-zeta-dun.vercel.app` for the API. Override them with `VENT_WEB_URL` and `VENT_API_URL` when needed. The test does not save screenshots, traces, or video. Keep the OTP in the local PowerShell environment only; do not commit it or paste it into chat. Clear it after the run with `Remove-Item Env:VENT_TEST_OTP` (and clear the email variable as well).

## Sign in manually against the deployed API

Install the current debug app with:

```powershell
.\gradlew.bat :androidApp:installDebug
```

Open Vent, enter an email already registered for the event, tap **Send code**, enter the six-digit email code, and tap **Verify and continue**. This manual path sends a real OTP and uses the configured API. Keep the OTP private and do not add it to screenshots or logs.

## Startup session restore

The app checks for a saved session during startup. The restore check now has an eight-second timeout; if the API is unresponsive, the app transitions to sign-in with an error instead of leaving the restoration screen spinning indefinitely. The app does not require a specific JDK release; use a JDK supported by the committed Android Gradle Plugin and the local Android SDK.
