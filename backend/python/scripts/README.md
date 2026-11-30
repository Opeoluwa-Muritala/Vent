# Verify the existing shared database

Flask and Ktor now use the same populated Flyway-managed project tables.
Set their `DATABASE_URL` variables to the same Neon project, branch and database.
Set Flask `JWT_SECRET` to the Ktor signing secret; `SECRET_KEY` is a fallback.
Never paste signing secrets or database passwords into SQL or commit them.

Run `verify_shared_data.sql` in Neon SQL Editor to inspect the two existing
demo accounts, their event roles and the existing domain record counts. It is
read-only. No additional users, events, private-schema tables or reseeding are
required to test your existing accounts.

Redeploy Vercel, request a fresh code and sign in through that same API. Users
are matched case-insensitively in `users`, roles come from `user_roles`, and
events/sessions come from the existing relational tables. Old tokens issued
by the previous private-schema backend require a fresh sign-in.

The retired Alembic migrations are blocked from running. Shared schema changes
are managed by the Ktor/Flyway migration files. Existing `vent_py_*` tables,
if created earlier, are unused and are left untouched.
