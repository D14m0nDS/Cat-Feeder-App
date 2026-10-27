from uuid import uuid4
from datetime import datetime, timezone

from sqlalchemy import String, Integer, DateTime, Boolean, ForeignKey, Index, text
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.db import Base

class Schedule(Base):
    __tablename__ = "schedules"
    __table_args__ = (
        Index(
            "uq_schedules_one_active",
            "is_active",
            unique=True,
            postgresql_where=text("is_active"),
        ),
    )

    id: Mapped[str] = mapped_column(
        String(36),
        primary_key=True,
        default=lambda: str(uuid4())
    )

    name: Mapped[str] = mapped_column(
        String(50),
        unique=True,
        nullable=False,
    )

    is_active: Mapped[bool] = mapped_column(
        Boolean,
        default=False,
    )

    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
    )

    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
        onupdate=lambda: datetime.now(timezone.utc),
    )

    feedings: Mapped[list["ScheduleFeeding"]] = relationship(
        "ScheduleFeeding",
        back_populates="schedule",
        cascade="all, delete-orphan",
        order_by="ScheduleFeeding.order_index"
    )

class ScheduleFeeding(Base):
    __tablename__ = "schedule_feedings"

    id: Mapped[int] = mapped_column(
        Integer,
        primary_key=True,
    )

    schedule_id: Mapped[str] = mapped_column(
        ForeignKey("schedules.id"),
        nullable=False,
    )

    time: Mapped[str] = mapped_column(
        String(5),
        nullable=False,
    )

    compartments: Mapped[int] = mapped_column(
        Integer,
        nullable=False,
    )

    order_index: Mapped[int] = mapped_column(
        Integer,
        nullable=False,
    )

    schedule: Mapped["Schedule"] = relationship(
        "Schedule",
        back_populates="feedings"
    )