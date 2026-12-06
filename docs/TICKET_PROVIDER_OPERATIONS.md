# Ticket integration operations

The Flask API remains the active runtime. Neon PostgreSQL is the production database and Flyway migrations under `server/src/main/resources/db/migration` are authoritative. Apply V6 and V7 before enabling `TICKET_IDENTITY_ENABLED=true`. Keep V8 staged until every booking writer uses `ticket_id`; the legacy Ktor runtime refuses a schema containing `event_tickets` and targets Flyway V5.

The worker runs separately with `python -m vent_backend.worker`. It requires PostgreSQL and deployment configuration for `PROVIDER_CREDENTIAL_KEYS` (a JSON object of base64-encoded 32-byte keys) and `PROVIDER_CREDENTIAL_KEY_VERSION`. Credentials are encrypted with AES-GCM and never returned in DTOs. Worker leases last 60 seconds and retry transient provider failures with bounded attempts. Disconnect increments the connection generation, clears encrypted credentials, cancels queued work, and causes in-flight results to fail closed.

Bevy remains disabled until an authorized HQ Administrator account has verified endpoint permissions, event scoping, pagination, identifiers, status mapping, and a successful live test. File import is the supported fallback. Do not enable provider polling from the API until that gate is recorded.

Use the organizer setup endpoint to configure IANA timezone and venue. Publish is server-gated by attendee source, sessions, timing/check-in windows, halls, and published seating. The API uses server time for preview, pass, admission, and job expiry.
