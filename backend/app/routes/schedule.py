from uuid import uuid4
from fastapi import APIRouter

from app.schemas import SetScheduleRequest
from app.mqtt_client import publish_command

router = APIRouter(
    prefix="/schedule",
    tags=["Schedule"],
)
