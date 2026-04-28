from paho.mqtt import client as mqtt
import json
import threading

MQTT_HOST = "mqtt"
MQTT_PORT = 1883

TOPIC_COMMANDS = "catfeeder/device/commands"
TOPIC_COMMAND_RESULTS = "catfeeder/device/command-result"

mqtt_client = mqtt.Client(
    mqtt.CallbackAPIVersion.VERSION2
)

pending_commands = {}

def on_connect(client, userdata, flags, reason_code, properties):
    print(f"MQTT connected. reason_code={reason_code}")

    client.subscribe(TOPIC_COMMAND_RESULTS)
    print(f"Subscribed to {TOPIC_COMMAND_RESULTS}")

def on_message(client, userdata, message):
    try:
        payload_text = message.payload.decode("utf-8")
        payload = json.loads(payload_text)

        print(f"MQTT message received on {message.topic}: {payload}")

        command_id = payload.get("command_id")

        if command_id in pending_commands:
            pending_commands[command_id]["response"] = payload
            pending_commands[command_id]["event"].set()

    except Exception as error:
        print(f"Failed to process MQTT message: {error}")


def connect_mqtt():
    print("Connecting to MQTT broker...")

    mqtt_client.on_connect = on_connect
    mqtt_client.on_message = on_message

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