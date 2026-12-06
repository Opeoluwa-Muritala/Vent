# Ticket integration requirement matrix

| Requirement area | Implementation | Verification / gate |
|---|---|---|
| Ticket identity and holder linking | `event_tickets`, `ticket_sources`, verified OTP linking, audited holder assignment | `test_tickets.py`; V6 migration review |
| File attendee import | Bounded UTF-8 CSV/XLSX parser, mappings, staged expiring preview, idempotent confirmation | Parser and ticket tests; XLSX/Postgres checks pending |
| Agenda import and readiness | Event setup, timezone validation, agenda preview/template, publish readiness | API implementation; client visual verification pending |
| Provider registry and sync | Safe registry, encrypted credentials, leases/retries/history, Bevy adapter disabled | Bevy live credentials and field mapping gate |
| Ticket passes and admission | Ticket revision claims, event admission records, staff search/invites, structured outcomes | Ticket/event tests; concurrent Postgres race check pending |
| Booking transition | Expand/backfill in V6; switch SQL staged in `server/schema-proposals/ticket_booking_switch.sql` | Deploy with all booking writers together |
| Design system | PDF blue/orange semantic roles, contrast-checked primary override, 4/8 dp shapes and spacing | Python/backend checks; no Gradle verification by instruction |
| Media behavior | 5 MiB JPEG/PNG input, 1600 px long edge, JPEG quality 80, metadata-stripping re-encode | Existing image tests plus implementation review |
| Operations | Neon-compatible ORM mappings, separate worker entry point, Ktor fail-closed guard | Full Flask suite 45 passed; no production/Neon execution |
