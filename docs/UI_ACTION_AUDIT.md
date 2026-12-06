# UI action fixes

The routed Compose UI now uses server-confirmed operations instead of placeholder success states.

## Roles

`Role` has three values: `ATTENDEE`, `ORGANIZER`, and `STAFF`. Staff enter a check-in-only screen with session selection, pass scanning, attendee search, manual check-in, event switching, and sign-out. Staff cannot navigate to organizer or attendee features. The Flask API independently restricts staff to check-in operations and the attendee/session information needed for them.

## Corrected interactions

- Door scanning mounts the platform camera. Signed event passes are verified against the selected event/session before attendance is recorded. Duplicate scans do not award points again. Invalid, expired, foreign-event, unassigned, and closed-session requests fail without displaying success.
- The attendee pass QR uses its issued token. The obsolete static QR and simulated scanner are no longer used.
- Start/end session actions persist session phase. Ending a session closes further check-ins. The UI asks for confirmation before ending it.
- Organizer seating uses the interactive map and existing row/seat editor. Drafts save separately from published layouts. Assignment preview and commit use versioned server operations. Accessible-seat requests are respected during assignment.
- CSV import parses quoted values, allows real column mapping, and reports invalid rows and duplicates. Group and accessibility values are submitted and stored.
- Session creation submits check-in opening/closing times, venue selection, and speaker. Existing halls are reused by name.
- Poll creation, voting, pause/resume, closing, and results use the API. Visible poll results refresh every second without an explanatory refresh label. Polling is cancelled when leaving the relevant screen.
- Notifications request platform permission. Profile activity and personal settings sync through the authenticated preferences endpoint, with local pending changes replayed after reconnect. Directions use the attendee's assigned seat and actual layout instead of fixed C4 instructions.
- Recap generation uses the API, and attendee recap totals use returned data.
- Obsolete setup/theme surfaces delegate to the maintained setup screen. Informational speaker chips no longer advertise an empty click action.

## Validation

Python regression tests cover event isolation, staff authorization, signed-pass check-in, duplicate scans, ended sessions, draft/publish separation, attendee metadata, and poll lifecycle. Shared Kotlin tests were added for CSV mapping, staff navigation restrictions, and refreshing poll results.

The final focused Python run passed all seven tests. Ruff and whitespace checks passed. An earlier full Python run had 39 passing tests and one failure in `test_refresh_rotation_keeps_one_session_and_logout_releases_its_slot`; that authentication-refresh failure is outside the UI-action implementation.

Gradle was stopped at the user's request and must not be run without a new instruction. Kotlin compilation, instrumented UI tests, and physical-camera verification remain unverified in this change. Offline changes now remain locally available and sync through the preferences endpoint when the authenticated backend reconnects. The added operations target the active Flask backend; the legacy Ktor service does not implement the new endpoints.

## UI review

| Check | Status |
| --- | --- |
| Existing theme and spacing tokens | Source checked |
| Material controls and touch targets | Source checked |
| Loading, empty, error, and confirmed-success states | Source checked |
| Staff authorization in UI and API | Regression tested |
| Check-in light/dark state previews | Added; rendering unverified |
| Kotlin build, lint, and instrumented tests | Not run: user instruction |
| Camera permission, hardware torch, and QR scan on devices | Requires device verification |

