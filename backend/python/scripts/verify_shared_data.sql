-- Read-only verification of the existing shared project data. No inserts or resets.
SELECT current_database() AS database_name, current_schema() AS schema_name;

SELECT u.id, u.name, u.email, r.role, e.id AS event_id, e.title
FROM public.users AS u
LEFT JOIN public.user_roles AS r ON r.user_id = u.id
LEFT JOIN public.events AS e ON e.id = r.event_id
WHERE lower(u.email) IN (
    'muritalaopeoluwa1@gmail.com',
    'm.o.j.muritalaopeoluwajoel@gmail.com'
)
ORDER BY u.email, e.title;

SELECT
    (SELECT count(*) FROM public.events) AS events,
    (SELECT count(*) FROM public.sessions) AS sessions,
    (SELECT count(*) FROM public.halls) AS halls,
    (SELECT count(*) FROM public.bookings) AS bookings;
