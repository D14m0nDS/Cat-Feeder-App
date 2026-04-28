from paho.mqtt import client as mqtt
import json

MQTT_HOST = "mqtt"
MQTT_PORT = 1883

TOPIC_COMMANDS = "catfeeder/device/commands"

mqtt_client = mqtt.Client(
    mqtt.CallbackAPIVersion.VERSION2
)

def on_connect(client, userdata, flags, reason_code, properties):
    print(f"MQTT connected. reason_code={reason_code}")


def connect_mqtt():
    print("Connecting to MQTT broker...")

    mqtt_client.on_connect = on_connect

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