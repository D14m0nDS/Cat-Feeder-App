from uuid import uuid4
from fastapi import APIRouter, Depends

from app.auth import require_api_key
from app.command_guard import command_guard
from app.schemas import DeviceCommandResponse, DeviceStatusResponse, FeedRequest, WaterRequest
from app.mqtt_client import publish_command_and_wait

router = APIRouter(
    prefix="/device",
    tags=["Device"],
    dependencies=[Depends(require_api_key)],
)

_GUARDED_COMMANDS = {
    "dispense_food": "feed",
    "pump_water": "water",
    "stop_all": "stop",
}

def wait_for_device(payload: dict) -> DeviceCommandResponse:
    command = payload["command"]

    with command_guard.hold(_GUARDED_COMMANDS[command]):
        return _wait_for_device(payload)


def _wait_for_device(payload: dict) -> DeviceCommandResponse:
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
def get_status() -> DeviceStatusResponse:
    try:
        outcome = publish_command_and_wait({
            "command_id": str(uuid4()),
            "command": "get_status",
        })
    except Exception as error:
        print(f"MQTT status request failed: {error}")
        return DeviceStatusResponse(device_status="publish_failed")

    if outcome.get("status") == "response_received":
        body = outcome.get("response") or {}
        detail = body.get("result")
        if body.get("status") == "success":
            return DeviceStatusResponse(
                device_status=detail or "ok",
                device_detail=detail,
                stored_count=body.get("stored_count"),
                local_time=body.get("local_time"),
            )
        return DeviceStatusResponse(
            device_status="rejected",
            device_detail=detail,
        )

    mqtt_meta = outcome.get("mqtt") or {}
    if mqtt_meta.get("mqtt_result_code", 1) != 0:
        return DeviceStatusResponse(device_status="publish_failed")

    return DeviceStatusResponse(device_status="timeout")