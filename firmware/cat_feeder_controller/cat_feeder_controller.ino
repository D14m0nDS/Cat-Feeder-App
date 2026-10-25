#include <WiFi.h>
#include <PubSubClient.h>

const char* WIFI_SSID = "VIVACOM_FiberNet_0396";
const char* WIFI_PASSWORD = "0224617049";

const char* MQTT_SERVER = "192.168.1.6";
const int MQTT_PORT = 1883;

const char* TOPIC_STATUS = "catfeeder/device/status";
const char* TOPIC_TELEMETRY = "catfeeder/device/telemetry";
const char* TOPIC_COMMANDS = "catfeeder/device/commands";
const char* TOPIC_COMMAND_RESULT = "catfeeder/device/command-result";

WiFiClient espClient;
PubSubClient mqttClient(espClient);

unsigned long lastPublish = 0;

void connectToWiFi() {
  Serial.println();
  Serial.println("Connecting to WiFi...");

  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);

  while (WiFi.status() != WL_CONNECTED) {
    delay(500);
    Serial.print(".");
  }

  Serial.println();
  Serial.println("WiFi connected!");
  Serial.print("ESP32 IP: ");
  Serial.println(WiFi.localIP());
}

void handleCommand(char* topic, byte* payload, unsigned int length) {
  Serial.print("Command received on topic: ");
  Serial.println(topic);

  String message = "";

  for (unsigned int i = 0; i < length; i++) {
    message += (char)payload[i];
  }

  Serial.print("Payload: ");
  Serial.println(message);

  if (message == "{\"command\":\"ping\"}") {
    mqttClient.publish(
      TOPIC_COMMAND_RESULT,
      "{\"command\":\"ping\",\"result\":\"pong\",\"status\":\"success\"}"
    );
  } else if (message == "{\"command\":\"feed_test\"}") {
    mqttClient.publish(
      TOPIC_COMMAND_RESULT,
      "{\"command\":\"feed_test\",\"result\":\"received\",\"status\":\"success\"}"
    );
  } else {
    mqttClient.publish(
      TOPIC_COMMAND_RESULT,
      "{\"result\":\"unknown_command\",\"status\":\"error\"}"
    );
  }
}

void connectToMQTT() {
  while (!mqttClient.connected()) {
    Serial.print("Connecting to MQTT broker... ");

    String clientId = "catfeeder-esp32-";
    clientId += String((uint32_t)ESP.getEfuseMac(), HEX);

    if (mqttClient.connect(clientId.c_str())) {
      Serial.println("connected!");

      mqttClient.publish(TOPIC_STATUS, "online");
      mqttClient.publish(TOPIC_TELEMETRY, "ESP32 connected to MQTT broker");

      mqttClient.subscribe(TOPIC_COMMANDS);
      Serial.print("Subscribed to: ");
      Serial.println(TOPIC_COMMANDS);

    } else {
      Serial.print("failed, rc=");
      Serial.print(mqttClient.state());
      Serial.println(" retrying in 3 seconds");

      delay(3000);
    }
  }
}

void setup() {
  Serial.begin(115200);
  delay(1000);

  Serial.println("Cat Feeder ESP32 MQTT Command Test");

  connectToWiFi();

  mqttClient.setServer(MQTT_SERVER, MQTT_PORT);
  mqttClient.setCallback(handleCommand);

  connectToMQTT();
}

void loop() {
  if (!mqttClient.connected()) {
    connectToMQTT();
  }

  mqttClient.loop();

  unsigned long now = millis();

  if (now - lastPublish > 5000) {
    lastPublish = now;

    String message = "{";
    message += "\"device\":\"catfeeder-esp32\",";
    message += "\"event\":\"heartbeat\",";
    message += "\"uptime_ms\":";
    message += String(millis());
    message += "}";

    mqttClient.publish(TOPIC_TELEMETRY, message.c_str());

    Serial.print("Published telemetry: ");
    Serial.println(message);
  }
}