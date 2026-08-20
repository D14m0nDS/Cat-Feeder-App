from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.db import get_db
from app.schemas import ScheduleCreate, ScheduleResponse
from app.models import ScheduleFeeding, Schedule


router = APIRouter(
    tags=["Schedule"],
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

    feedings: list[ScheduleFeeding] = []

    for i, feeding_data in enumerate(request.feedings):
        feeding = ScheduleFeeding(
            time = feeding_data.time,
            compartments=feeding_data.compartments,
            order_index=i
        )      
        feedings.append(feeding)

    schedule.feedings = feedings

    db.add(schedule)

    try:
        db.flush()
        db.commit()

    except IntegrityError:
        db.rollback()

        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Schedule with this name already exists"
        )

    db.refresh(schedule)

    return schedule 


@router.get(
    "/schedule/{schedule_id}",
    response_model=ScheduleResponse,
    status_code=status.HTTP_200_OK,
)
def get_schedule_by_id(
    schedule_id: str,
    db: Session = Depends(get_db)
):
    pass