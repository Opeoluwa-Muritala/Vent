-- Expand/backfill only. Legacy booking uniqueness is intentionally retained until
-- every booking writer switches to ticket identity in one later migration.
CREATE TABLE event_tickets (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL REFERENCES events(id),
    user_id UUID REFERENCES users(id),
    legacy_user_id UUID REFERENCES users(id),
    holder_name VARCHAR(120) NOT NULL DEFAULT '',
    holder_email VARCHAR(254),
    phone VARCHAR(40),
    ticket_type VARCHAR(120) NOT NULL DEFAULT 'General',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','INACTIVE')),
    inactive_reason VARCHAR(120),
    source VARCHAR(20) NOT NULL CHECK (source IN ('MANUAL','FILE','PROVIDER')),
    revision INTEGER NOT NULL DEFAULT 1 CHECK (revision > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(event_id, id),
    UNIQUE(event_id, legacy_user_id),
    CHECK (holder_email IS NULL OR holder_email = lower(trim(holder_email)))
);
CREATE INDEX event_tickets_holder_idx ON event_tickets(holder_email, status);
CREATE INDEX event_tickets_user_idx ON event_tickets(user_id, event_id);
CREATE TABLE ticket_sources (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL,
    ticket_id UUID NOT NULL,
    provider VARCHAR(40) NOT NULL,
    provider_account VARCHAR(254) NOT NULL,
    external_event_id VARCHAR(254) NOT NULL,
    external_ticket_id VARCHAR(254) NOT NULL,
    order_id VARCHAR(254),
    provider_status VARCHAR(80),
    purchased_at TIMESTAMPTZ,
    normalized_hash CHAR(64) NOT NULL,
    FOREIGN KEY(event_id, ticket_id) REFERENCES event_tickets(event_id, id),
    UNIQUE(event_id, provider, provider_account, external_event_id, external_ticket_id)
);

-- Deterministic IDs need no extension and never merge two memberships.
INSERT INTO event_tickets (id, event_id, user_id, legacy_user_id, holder_name, holder_email, source)
SELECT md5('vent-ticket:' || r.event_id::text || ':' || r.user_id::text)::uuid,
       r.event_id, r.user_id, r.user_id, u.name, lower(trim(u.email)), 'MANUAL'
FROM user_roles r JOIN users u ON u.id = r.user_id
WHERE r.role = 'ATTENDEE'
ON CONFLICT (event_id, legacy_user_id) DO NOTHING;

ALTER TABLE bookings ADD COLUMN ticket_id UUID REFERENCES event_tickets(id);
UPDATE bookings b SET ticket_id = t.id
FROM sessions s, event_tickets t
WHERE b.session_id = s.id AND s.event_id = t.event_id
  AND b.user_id = t.legacy_user_id AND b.ticket_id IS NULL;
CREATE INDEX bookings_ticket_idx ON bookings(ticket_id, session_id);
