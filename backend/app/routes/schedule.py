from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session, selectinload

from app.db import get_db
from app.schemas import ScheduleCreate, ScheduleResponse
from app.models import ScheduleFeeding, Schedule


router = APIRouter(
    tags=["Schedule"],
)


def get_schedule_or_404(schedule_id: str, db: Session) -> Schedule:
    schedule = db.scalar(
        select(Schedule).where(Schedule.id == schedule_id)
    )

    if schedule is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="No schedule found",
        )

    return schedule


def build_feedings(request: ScheduleCreate) -> list[ScheduleFeeding]:
    return [
        ScheduleFeeding(
            time=feeding.time,
            compartments=feeding.compartments,
            order_index=index,
        )
        for index, feeding in enumerate(request.feedings)
    ]


def commit_or_name_conflict(db: Session) -> None:
    try:
        db.flush()
        db.commit()
    except IntegrityError:
        db.rollback()
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Schedule with this name already exists",
        )


def lock_all_schedules(db: Session) -> list[Schedule]:
    statement = (
        select(Schedule)
        .options(selectinload(Schedule.feedings))
        .order_by(Schedule.id)
        .with_for_update()
    )
    return list(db.scalars(statement))


def require_schedule(schedule_id: str, schedules: list[Schedule]) -> Schedule:
    for schedule in schedules:
        if schedule.id == schedule_id:
            return schedule

    raise HTTPException(
        status_code=status.HTTP_404_NOT_FOUND,
        detail="No schedule found",
    )

@router.post(
    "/schedule",
    response_model=ScheduleResponse,
    status_code=status.HTTP_201_CREATED,
)
def create_schedule(
    request: ScheduleCreate,
    db: Session = Depends(get_db)
):
    schedule = Schedule(
        name=request.name,
        is_active=False
    )

    schedule.feedings = build_feedings(request)

    db.add(schedule)
    commit_or_name_conflict(db)
    db.refresh(schedule)

    return schedule


@router.get(
    "/schedule",
    response_model=list[ScheduleResponse],
    status_code=status.HTTP_200_OK,
)
def list_schedules(db: Session = Depends(get_db)):
    statement = (
        select(Schedule)
        .options(selectinload(Schedule.feedings))
        .order_by(Schedule.created_at)
    )

    return list(db.scalars(statement))


@router.get(
    "/schedule/active",
    response_model=ScheduleResponse,
    status_code=status.HTTP_200_OK,
)
def get_active_schedule(db: Session = Depends(get_db)):
    statement = (
        select(Schedule)
        .options(selectinload(Schedule.feedings))
        .where(Schedule.is_active.is_(True))
    )
    active_schedules = list(db.scalars(statement))

    if not active_schedules:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="No active schedule",
        )

    if len(active_schedules) > 1:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="More than one schedule is active",
        )

    return active_schedules[0]


@router.get(
    "/schedule/{schedule_id}",
    response_model=ScheduleResponse,
    status_code=status.HTTP_200_OK,
)
def get_schedule_by_id(
    schedule_id: str,
    db: Session = Depends(get_db),
):
    return get_schedule_or_404(schedule_id, db)


@router.put(
    "/schedule/{schedule_id}",
    response_model=ScheduleResponse,
    status_code=status.HTTP_200_OK,
)
def update_schedule(
    schedule_id: str,
    request: ScheduleCreate,
    db: Session = Depends(get_db),
):
    schedule = get_schedule_or_404(schedule_id, db)

    schedule.name = request.name
    schedule.updated_at = datetime.now(timezone.utc)
    schedule.feedings = build_feedings(request)

    commit_or_name_conflict(db)
    db.refresh(schedule)

    return schedule


@router.delete(
    "/schedule/{schedule_id}",
    status_code=status.HTTP_204_NO_CONTENT,
)
def delete_schedule(
    schedule_id: str,
    db: Session = Depends(get_db),
):
    schedule = get_schedule_or_404(schedule_id, db)

    db.delete(schedule)
    db.commit()


@router.post(
    "/schedule/{schedule_id}/activate",
    response_model=ScheduleResponse,
    status_code=status.HTTP_200_OK,
)
def activate_schedule(
    schedule_id: str,
    db: Session = Depends(get_db),
):
    schedules = lock_all_schedules(db)
    schedule = require_schedule(schedule_id, schedules)
    now = datetime.now(timezone.utc)

    for other in schedules:
        if other.id != schedule.id and other.is_active:
            other.is_active = False
            other.updated_at = now

    if not schedule.is_active:
        schedule.is_active = True
        schedule.updated_at = now

    db.commit()
    db.refresh(schedule)

    return schedule


@router.post(
    "/schedule/{schedule_id}/deactivate",
    response_model=ScheduleResponse,
    status_code=status.HTTP_200_OK,
)
def deactivate_schedule(
    schedule_id: str,
    db: Session = Depends(get_db),
):
    schedules = lock_all_schedules(db)
    schedule = require_schedule(schedule_id, schedules)

    if schedule.is_active:
        schedule.is_active = False
        schedule.updated_at = datetime.now(timezone.utc)

    db.commit()
    db.refresh(schedule)

    return schedule
