"""Legacy private-schema migrations are retired; Flyway owns the shared schema."""

raise RuntimeError(
    "Flask now uses the existing Ktor/Flyway tables. Do not run legacy Alembic "
    "upgrades or downgrades. Apply server/src/main/resources/db/migration with "
    "the Ktor/Flyway deployment against the same Neon database and branch."
)
