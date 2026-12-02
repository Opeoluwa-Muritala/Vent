# Vent UI action and screen audit

This is a source-level audit of the current Compose UI and API. It records controls whose handlers do not complete the action implied by their label, and screens for which the current UI/API has no complete flow. The Compose UI test added in `frontend/androidApp/src/androidTest/kotlin/app/vent/VentUserJourneyTest.kt` covers attendee login, tab navigation, and a scrollable screen using a fake API. It does not yet validate every control or organizer workflow.

## Controls that need a product decision

| Screen | Control | Current behavior | Candidate behavior for review |
| --- | --- | --- | --- |
| Event setup | Manage speakers | No action is connected. | Open a speaker directory where event organizers can create, edit, and remove speaker profiles. This needs speaker CRUD API support. |
| Event setup | Customise theme | No action is connected from this screen. | Open the existing theme editor and persist the selected event theme. Confirm whether theme changes are organizer-only and immediately visible to attendees. |
| Event setup | Publish event | No action is connected. | Publish the event through an API operation that changes `events.published`, with a confirmation step. |
| Live controls | End session | No action is connected. | End the selected session, prevent further check-ins, and retain attendance records. Requires a session state API operation. |
| Organizer schedule | Hall selector | The selector does not apply a hall choice. | Load event halls, let the organizer select one, and save that hall on the session. |
| Organizer seating | Add seat / Remove seat / Move up / Move down / Add row | The controls are present but their current handlers do not update or persist the layout. | Edit the selected row and seats, with undo or confirmation for destructive changes. |
| Organizer seating | Run preview again / Confirm assignment | These controls do not complete the corresponding preview/commit API flow. | Call the assignment preview endpoint, show its result, then commit that preview on explicit confirmation. |
| Organizer seating | Save draft / Publish layout | The current controls do not persist a draft or publish a new layout version. | Save a versioned hall layout draft and publish it with a separate confirmation. |
| Theme builder | Reset to generated / Apply theme | The controls do not complete a durable reset or apply operation; the builder also has no normal navigation route. | Link the screen from event setup, provide a generated-theme preview, then save/apply it to the event. |
| Theme builder | Get directions / Set reminder | The controls are not connected to a working directions or reminder flow. | Open the venue directions screen / schedule a local reminder after asking for the needed permission. |
| Profile | Notification permission | The control does not complete the platform permission request and preference save. | Request notification permission on Android/iOS, explain denial, and persist the selected reminder preferences. |
| Scanner | Vent Live Scanner chip | The chip is a status label with no action. | Keep it as a non-interactive status label, or make it open scanner setup/help. |
| Scanner | Help | The control has no help destination. | Open a short guide covering camera permission, pass scanning, and duplicate/invalid pass responses. |
| Organizer dialog | Speaker chips | Chip click handlers are empty. | Remove click affordance if they are informational, or open the selected speaker profile. |

No candidate behavior above has been implemented as part of this audit. Please decide which behavior you want for each row before those product flows are built.

## Missing screens and API operations

### Organizer team management

There is no screen to invite, list, or remove event co-organizers. The existing attendee-import operation assigns attendee membership; it must not be used to grant organizer access. The API needs an event-scoped organizer membership operation before a team-management UI can be completed.

Decisions needed: who may invite co-organizers, whether invitees must verify email first, which roles are available (organizer versus staff), and whether organizers may remove themselves or the event owner.

### Speaker management

The event setup surface advertises speaker management, but the API currently supports speaker image upload only and has no speaker profile CRUD flow. The UI needs a speaker list, create/edit form, and profile detail state after the service contract is defined.

### Event publication and session lifecycle

The database stores event publication state, but there is no matching API action wired to the event setup control. Session end/pause lifecycle actions also lack complete API-backed state transitions. A visible control should only be enabled when its state change is persisted and reflected in attendee views.

### Theme editing and navigation

Theme-building UI exists in source but is not reachable from normal navigation. Its apply/reset/directions/reminder actions need API or platform behavior and an entry point from event setup.

## Coverage status

- Android login and OTP verification: covered by a fake API Compose UI journey; test execution is left to the repository owner.
- Attendee navigation, Quests scrolling, and pass screen: included in that same journey.
- Organizer flows: not covered by the current instrumented journey.
- Web deployed login: not captured or exercised in this pass.
- Actual Android screenshot: captured from the running installed Vent app at `docs/images/actual/android-login.png`.
