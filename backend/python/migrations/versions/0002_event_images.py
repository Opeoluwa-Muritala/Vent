"""Persist private event and speaker image object keys."""

import sqlalchemy as sa
from alembic import op

revision = "0002"
down_revision = "0001"
branch_labels = None
depends_on = None


def upgrade():
    op.create_table(
        "vent_py_event_images",
        sa.Column("event_id", sa.String(36), sa.ForeignKey("vent_py_events.id"), primary_key=True),
        sa.Column("subject", sa.String(36), primary_key=True),
        sa.Column("object_key", sa.String(300), nullable=False),
    )


def downgrade():
    op.drop_table("vent_py_event_images")
