from uuid import uuid4
from fastapi import APIRouter

from app.schemas import FeedRequest, WaterRequest
from app.mqtt_client import publish_command

router = APIRouter(
    prefix="/device",
    tags=["Device"],
)

@router.post("/feed")
def feed_device(request: FeedRequest):
    payload = {
        "command_id": str(uuid4()),
        "command": "dispense_food",
        "compartments": request.compartments,
    }

    result = publish_command(payload)

    return {
        "status": "command_published",
        "command": payload,
        "mqtt": result
    }

@router.post("/water")
def pump_water(request: WaterRequest):
    payload = {
        "command_id": str(uuid4()),
        "command": "pump_water",
        "duration_ms": request.duration_ms
    }

    result = publish_command(payload)

    return {
        "status": "command_published",
        "command": payload,
        "mqtt": result
    }

@router.post("/stop")
def stop_all():
    payload = {
        "command_id": str(uuid4()),
        "command": "stop_all"
    }

    result = publish_command(payload)

    return {
        "status": "command_published",
        "command": payload,
        "mqtt": result
    }