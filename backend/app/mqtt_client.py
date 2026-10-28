from paho.mqtt import client as mqtt
import json
import os
import threading
import time

MQTT_HOST = "mqtt"
MQTT_PORT = 1883

TOPIC_COMMANDS = "catfeeder/device/commands"
TOPIC_COMMAND_RESULTS = "catfeeder/device/command-result"
TOPIC_STATUS = "catfeeder/device/status"
DEVICE_TIMEZONE = "Europe/Sofia"

mqtt_client = mqtt.Client(
    mqtt.CallbackAPIVersion.VERSION2
)

pending_commands = {}
sync_guard = threading.Lock()
sync_state = {"running": False, "again": False}

def request_schedule_sync(delay_seconds=0):
    start_worker = False

    with sync_guard:
        if sync_state["running"]:
            sync_state["again"] = True
        else:
            sync_state["running"] = True
            start_worker = True

    if start_worker:
        threading.Thread(
            target=run_schedule_sync,
            args=(delay_seconds,),
            daemon=True,
        ).start()

def sync_device_clock():
    from datetime import datetime
    from uuid import uuid4
    from zoneinfo import ZoneInfo

    try:
        now = datetime.now(ZoneInfo(DEVICE_TIMEZONE))
        offset = now.utcoffset()
        if offset is None:
            print("Clock sync skipped: timezone has no offset")
            return

        payload = {
            "command_id": str(uuid4()),
            "command": "sync_time",
            "epoch": int(now.timestamp()),
            "offset_minutes": int(offset.total_seconds() // 60),
        }
        print(f"Syncing clock to {now.isoformat()}")
        outcome = publish_command_and_wait(payload)
        print(f"Clock sync finished with status {outcome['status']}")
    except Exception as error:
        print(f"Clock sync failed: {error}")

def run_schedule_sync(delay_seconds=0):
    if delay_seconds:
        time.sleep(delay_seconds)

    try:
        while True:
            sync_device_clock()
            sync_active_schedule()

            with sync_guard:
                if not sync_state["again"]:
                    sync_state["running"] = False
                    return
                sync_state["again"] = False
    except Exception as error:
        print(f"Schedule sync failed: {error}")
        with sync_guard:
            sync_state["running"] = False
            sync_state["again"] = False

def sync_active_schedule():
    from uuid import uuid4

    from sqlalchemy import select
    from sqlalchemy.orm import selectinload

    from app.db import SessionLocal
    from app.models import Schedule

    db = SessionLocal()
    try:
        active_schedules = list(db.scalars(
            select(Schedule)
            .where(Schedule.is_active.is_(True))
            .options(selectinload(Schedule.feedings))
        ))
    finally:
        db.close()

    if len(active_schedules) > 1:
        print("Schedule sync skipped: more than one active schedule")
        return

    if not active_schedules:
        payload = {
            "command_id": str(uuid4()),
            "command": "clear_schedule",
        }
    else:
        schedule = active_schedules[0]
        payload = {
            "command_id": str(uuid4()),
            "command": "set_schedule",
            "feedings": [
                {
                    "time": feeding.time,
                    "compartments": feeding.compartments,
                }
                for feeding in schedule.feedings
            ],
        }

    print(f"Syncing schedule because the device or backend connected: {payload['command']}")
    outcome = publish_command_and_wait(payload)
    print(f"Schedule sync finished with status {outcome['status']}")

def on_connect(client, userdata, flags, reason_code, properties):
    print(f"MQTT connected. reason_code={reason_code}")

    client.subscribe(TOPIC_COMMAND_RESULTS)
    client.subscribe(TOPIC_STATUS)
    print(f"Subscribed to {TOPIC_COMMAND_RESULTS} and {TOPIC_STATUS}")
    request_schedule_sync()

def on_message(client, userdata, message):
    try:
        payload_text = message.payload.decode("utf-8").strip()

        if message.topic == TOPIC_STATUS and payload_text == "online":
            print("ESP32 announced that it is online")
            request_schedule_sync(delay_seconds=1)
            return

        payload = json.loads(payload_text)

        print(f"MQTT message received on {message.topic}: {payload}")

        command_id = payload.get("command_id")

        if command_id in pending_commands:
            pending_commands[command_id]["response"] = payload
            pending_commands[command_id]["event"].set()

    except Exception as error:
        print(f"Failed to process MQTT message: {error}")


def apply_mqtt_credentials(client) -> None:
    username = os.getenv("MQTT_USERNAME", "").strip()
    password = os.getenv("MQTT_PASSWORD", "")
    if not username and password == "":
        return
    if not username or password == "":
        raise RuntimeError(
            "MQTT_USERNAME and MQTT_PASSWORD must both be set"
        )
    client.username_pw_set(username, password)


def connect_mqtt():
    print("Connecting to MQTT broker...")

    mqtt_client.on_connect = on_connect
    mqtt_client.on_message = on_message
    apply_mqtt_credentials(mqtt_client)

    mqtt_client.connect(
        MQTT_HOST, 
        MQTT_PORT, 
        60
    )
    mqtt_client.loop_start()

    print("MQTT network loop started")


def disconnect_mqtt():
    print("Disconnecting from MQTT broker...")

    mqtt_client.loop_stop()
    mqtt_client.disconnect()

    print("MQTT client disconnected")


def publish_command(payload: dict):
    message = json.dumps(payload)

    print(f"Publishing MQTT command: {message}")

    result = mqtt_client.publish(
        TOPIC_COMMANDS, 
        message
    )

    if result.rc != 0:
        print(f"MQTT publish failed: {result.rc}")

    return {
        "topic": TOPIC_COMMANDS,
        "payload": payload,
        "mqtt_result_code": result.rc
    }

def publish_command_and_wait(payload: dict, timeout_seconds: int = 5):
    command_id = payload["command_id"]

    event = threading.Event()

    pending_commands[command_id] = {
        "event": event,
        "response": None
    }

    publish_result = publish_command(payload)

    was_received = event.wait(timeout_seconds)

    response = pending_commands.pop(command_id, {}).get("response")

    if not was_received:
        return {
            "status": "timeout",
            "command": payload,
            "mqtt": publish_result,
            "response": None
        }
    return {
        "status": "response_received",
        "command": payload,
        "mqtt": publish_result,
        "response": response
    }