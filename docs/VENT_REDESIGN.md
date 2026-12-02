# Vent redesign and API implementation

## Product overview

Vent shares an event between three roles: attendees join an event, organizers own event configuration, and staff handle check-in. Authentication, event membership, and attendee invitation use the production API and its shared PostgreSQL database.

## Target screens

The supplied redesign project contains 27 artboards. The list below records each workflow area for implementation and review.

| Role or area | Screens and states |
| --- | --- |
| Attendee | Login, Schedule, Session, Pass, Directions, Quests, Wrapped, Profile, Speaker, attendee loading/empty/error states |
| Organizer | Today, Schedule/Sessions, New Session, Live Controls, Seating, Occupancy, Attendees, Organizer Quests, Event Setup, Hall Editor, Speaker Editor, Pickers, organizer loading/empty/error states |
| Staff | Door Check-in, Door states |
| Themes | Theme Builder, Presets |

The project already has route-specific composables for these areas. `VentApp` provides top-level route navigation and passes the existing `VentUiState` and action callbacks through. The redesign work keeps that state path while using adaptive navigation based on Compose window size classes.

## Visual tokens

Values below come from the supplied `vent.css` bundle. The existing theme exposes these values through `VentTheme`, `Color.kt`, `Type.kt`, `Spacing.kt`, and `Shape.kt`.

| Token | Light | Dark |
| --- | --- | --- |
| Background | `#F5F5FB` | `#0D0C1A` |
| Surface/card | `#FFFFFF` | `#191830` |
| Text | `#17152E` | `#F1F0FA` |
| Muted text | `#55536E` | `#B5B3CF` |
| Border | `#DCDBEA` | `#34324F` |
| Soft surface | `#EAE9F5` | `#232240` |
| Primary | `#3B32CC` | `#B6B0FF` |
| Primary container | `#E6E4FF` | `#2E2A66` |
| Hero | `#1D1856` | `#262066` |
| Accent/live | `#FFC247` | `#FFC247` |
| Error | `#A8261D` | `#FF9A90` |

The reference uses Inter. It is loaded through Compose Resources from `composeResources/font/inter_variable.ttf`; its OFL license is in `assets/licenses/Inter-OFL.txt`. Mobile reference metrics use 20dp horizontal page padding, a 24dp top inset, 14dp common gaps, 18dp card corners, 22dp hero corners, 48dp fields, and 50dp primary actions.

The bundle also includes Teal and Plum theme presets. These provide event accent palettes while the base light/dark surfaces and text remain theme-driven.

## Adaptive layout

- `currentWindowAdaptiveInfo().windowSizeClass.windowWidthSizeClass` determines Compact, Medium, and Expanded layouts.
- `NavigationSuiteScaffold` supplies the bottom navigation on Compact windows and a navigation rail on wider windows. Focused organizer operations and compact camera check-in suppress top-level navigation as shown in the app flow.
- Screen content retains a centered maximum width on wide layouts. Existing compact auth and detail flows stay single-column.
- The project uses Navigation 3 for route state. Existing session/list routes remain owned by the app navigation model; the redesign does not replace application state or business logic with visual-only mock state.
- Shared UI code is in `commonMain`; Android, iOS, and Web-specific token persistence stays in platform source sets.

## Reference captures

These are screenshots of the supplied HTML design bundle, captured at browser viewport sizes for review. They are not screenshots of a newly compiled Vent binary.

### Login reference

![Login screen reference from the Vent redesign bundle](images/login-reference-mobile.png)

### Organizer attendee-list reference

![Organizer attendee-list reference from the Vent redesign bundle](images/attendees-reference-mobile.png)

## Authentication and membership flow

1. An attendee can request an OTP after an organizer has added their email to an event. Verification authenticates the account and the API returns the user’s event memberships.
2. An organizer selects **Organizer? Sign up** before requesting an OTP. After verification, the user can create an event. The API grants `ORGANIZER` membership only for that event.
3. Organizer eligibility is recorded by the verified organizer-signup OTP. `POST /events` rejects users without that verified intent, even if they can authenticate as an attendee.
4. An organizer imports attendee names and email addresses through `POST /events/{id}/attendees/import`. The endpoint creates any missing user rows and event-scoped `ATTENDEE` memberships. It never accepts a caller-supplied role.
5. The organizer UI refreshes the event’s attendee list from `GET /events/{id}/attendees`. The backend limits that list to attendee memberships and checks organizer/staff access.

The Flask API reads the same `users`, `user_roles`, `events`, `otp_codes`, and session tables as the Ktor/Flyway backend. The Python-specific legacy `vent_py_*` schema is not used.

## Persistent sessions

The API issues 15-minute access tokens and 30-day rotating refresh tokens. The app persists only the refresh token:

- Android encrypts the token with AES-GCM using an Android Keystore key.
- iOS stores the token in Keychain.
- Web uses an HttpOnly, Secure, SameSite=None cookie scoped to the refresh endpoint and credentialed CORS. Browser third-party-cookie restrictions can prevent persistence while the frontend and API are hosted on unrelated sites; same-site hosting or a reverse proxy is needed for reliable persistence in those browsers.

On app startup, the client exchanges the saved refresh token for a rotated pair, loads `/me` and `/events`, and restores the selected event. Sign out calls the API to revoke the session before clearing local token state.

## Verification notes

The backend API tests cover attendee import/listing, attendee rejection from event creation until organizer signup, and successful organizer signup.
