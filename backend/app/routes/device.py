from uuid import uuid4
from fastapi import APIRouter

from app.schemas import DeviceCommandResponse, FeedRequest, WaterRequest
from app.mqtt_client import publish_command_and_wait

router = APIRouter(
    prefix="/device",
    tags=["Device"],
)

def wait_for_device(payload: dict) -> DeviceCommandResponse:
    command = payload["command"]

    try:
        outcome = publish_command_and_wait(payload)
    except Exception as error:
        print(f"MQTT device command failed: {error}")
        return DeviceCommandResponse(
            command=command,
            device_status="publish_failed",
        )

    if outcome.get("status") == "response_received":
        body = outcome.get("response") or {}
        detail = body.get("result")
        if body.get("status") == "success":
            return DeviceCommandResponse(
                command=command,
                device_status=detail or "accepted",
                device_detail=detail,
            )
        return DeviceCommandResponse(
            command=command,
            device_status="rejected",
            device_detail=detail,
        )

    mqtt_meta = outcome.get("mqtt") or {}
    if mqtt_meta.get("mqtt_result_code", 1) != 0:
        return DeviceCommandResponse(
            command=command,
            device_status="publish_failed",
        )

    return DeviceCommandResponse(
        command=command,
        device_status="timeout",
    )

@router.post("/feed")
def feed_device(request: FeedRequest) -> DeviceCommandResponse:
    return wait_for_device({
        "command_id": str(uuid4()),
        "command": "dispense_food",
        "compartments": request.compartments,
    })

@router.post("/water")
def pump_water(request: WaterRequest) -> DeviceCommandResponse:
    return wait_for_device({
        "command_id": str(uuid4()),
        "command": "pump_water",
        "duration_ms": request.duration_ms,
    })

@router.post("/stop")
def stop_all() -> DeviceCommandResponse:
    return wait_for_device({
        "command_id": str(uuid4()),
        "command": "stop_all",
    })

@router.get("/status")
def get_status():
    payload = {
        "command_id": str(uuid4()),
        "command": "get_status"
    }

    result = publish_command_and_wait(payload)

    return {
        "status": "command_published",
        "command": payload,
        "mqtt": result
    }

@router.post("/restart")
def restart_device():
    payload = {
        "command_id": str(uuid4()),
        "command": "restart_device"
    }

    result = publish_command_and_wait(payload)

    return {
        "status": "command_published",
        "command": payload,
        "mqtt": result
    }