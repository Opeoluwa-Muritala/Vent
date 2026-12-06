-- Deploy only together with the ticket-capable Flask runtime. Ktor refuses this schema.
-- A booking belonging to a staff/organizer still needs a preserved manual ticket.
INSERT INTO event_tickets (id,event_id,user_id,legacy_user_id,holder_name,holder_email,source)
SELECT DISTINCT md5('vent-ticket:' || s.event_id::text || ':' || b.user_id::text)::uuid,
       s.event_id,b.user_id,b.user_id,u.name,lower(trim(u.email)),'MANUAL'
FROM bookings b JOIN sessions s ON s.id=b.session_id JOIN users u ON u.id=b.user_id
WHERE b.ticket_id IS NULL
ON CONFLICT(event_id,legacy_user_id) DO NOTHING;
UPDATE bookings b SET ticket_id=t.id FROM sessions s,event_tickets t
WHERE b.session_id=s.id AND t.event_id=s.event_id AND t.legacy_user_id=b.user_id AND b.ticket_id IS NULL;
ALTER TABLE bookings ALTER COLUMN ticket_id SET NOT NULL;
ALTER TABLE bookings ALTER COLUMN user_id DROP NOT NULL;
ALTER TABLE bookings DROP CONSTRAINT bookings_session_id_user_id_key;
ALTER TABLE bookings ADD CONSTRAINT bookings_session_ticket_unique UNIQUE(session_id,ticket_id);
