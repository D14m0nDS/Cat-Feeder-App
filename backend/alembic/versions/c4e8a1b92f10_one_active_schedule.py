"""allow only one active schedule

Revision ID: c4e8a1b92f10
Revises: 60bd19813339
Create Date: 2026-10-27 14:40:00

"""
from typing import Sequence, Union

from alembic import op


revision: str = "c4e8a1b92f10"
down_revision: Union[str, None] = "60bd19813339"
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    op.create_index(
        "uq_schedules_one_active",
        "schedules",
        ["is_active"],
        unique=True,
        postgresql_where="is_active",
    )


def downgrade() -> None:
    op.drop_index("uq_schedules_one_active", table_name="schedules")
