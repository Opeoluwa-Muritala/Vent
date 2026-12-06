-- These integration tables already exist in Neon. This migration only records
-- the Flyway boundary and ensures the supplied operational indexes exist.
CREATE INDEX IF NOT EXISTS import_previews_expiry_idx ON import_previews(expires_at);
CREATE INDEX IF NOT EXISTS integration_jobs_claim_idx ON integration_jobs(state, available_at);
CREATE UNIQUE INDEX IF NOT EXISTS integration_jobs_event_running_idx ON integration_jobs(event_id) WHERE state='RUNNING';
CREATE INDEX IF NOT EXISTS sync_runs_event_idx ON sync_runs(event_id, created_at DESC);
CREATE UNIQUE INDEX IF NOT EXISTS sync_runs_job_id_key ON sync_runs(job_id);
CREATE TABLE IF NOT EXISTS event_admissions (
    ticket_id UUID PRIMARY KEY REFERENCES event_tickets(id), event_id UUID NOT NULL REFERENCES events(id),
    staff_user_id UUID NOT NULL REFERENCES users(id), admitted_at TIMESTAMPTZ NOT NULL DEFAULT now(), ticket_revision INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS staff_invitations (
    id UUID PRIMARY KEY, event_id UUID NOT NULL REFERENCES events(id), email VARCHAR(254) NOT NULL,
    token_hash CHAR(64) NOT NULL UNIQUE, expires_at TIMESTAMPTZ NOT NULL, accepted_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ, created_by UUID NOT NULL REFERENCES users(id)
);
CREATE TABLE IF NOT EXISTS event_setup (
    event_id UUID PRIMARY KEY REFERENCES events(id), timezone VARCHAR(80) NOT NULL DEFAULT 'UTC',
    venue VARCHAR(300) NOT NULL DEFAULT '', attendee_source VARCHAR(20)
);
CREATE TABLE IF NOT EXISTS session_metadata (
    session_id UUID PRIMARY KEY REFERENCES sessions(id), speakers JSONB NOT NULL DEFAULT '[]'
);
CREATE TABLE IF NOT EXISTS wrapped_generation (
    event_id UUID PRIMARY KEY REFERENCES events(id), state VARCHAR(20) NOT NULL DEFAULT 'PENDING', generated_at TIMESTAMPTZ
);
