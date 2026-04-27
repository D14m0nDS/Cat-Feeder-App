from fastapi import FastAPI
from paho.mqtt import client as mqtt

app = FastAPI(title="Cat Feeder Backend")

MQTT_HOST = "mqtt"
MQTT_PORT = 1883

TOPIC_COMMANDS = "catfeeder/device/commands"

mqtt_client = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2)


@app.on_event("startup")
def startup_event():
    mqtt_client.connect(MQTT_HOST, MQTT_PORT, 60)
    mqtt_client.loop_start()


@app.on_event("shutdown")
def shutdown_event():
    mqtt_client.loop_stop()
    mqtt_client.disconnect()


@app.get("/")
def root():
    return {
        "service": "cat-feeder-backend",
        "status": "running"
    }


@app.post("/device/ping")
def ping_device():
    payload = "{\"command\":\"ping\"}"

    result = mqtt_client.publish(TOPIC_COMMANDS, payload)

    return {
        "published": True,
        "topic": TOPIC_COMMANDS,
        "payload": payload,
        "mqtt_result_code": result.rc
    }


@app.post("/device/feed-test")
def feed_test():
    payload = "{\"command\":\"feed_test\"}"

    result = mqtt_client.publish(TOPIC_COMMANDS, payload)

    return {
        "published": True,
        "topic": TOPIC_COMMANDS,
        "payload": payload,
        "mqtt_result_code": result.rc
    }