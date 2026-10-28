#include <WiFi.h>
#include <PubSubClient.h>
#include <ArduinoJson.h>
#include <Preferences.h>
#include <time.h>
#include <sys/time.h>
#include "secrets.h"

const char* TOPIC_STATUS = "catfeeder/device/status";
const char* TOPIC_TELEMETRY = "catfeeder/device/telemetry";
const char* TOPIC_COMMANDS = "catfeeder/device/commands";
const char* TOPIC_COMMAND_RESULT = "catfeeder/device/command-result";

WiFiClient espClient;
PubSubClient mqttClient(espClient);

struct FeedingSlot {
  char time[6];
  int compartments;
};

const int MAX_SLOTS = 3;
FeedingSlot scheduleSlots[MAX_SLOTS];
int scheduleCount = 0;

unsigned long lastPublish = 0;
unsigned long lastWifiAttempt = 0;
unsigned long lastMqttAttempt = 0;
bool wifiAnnounced = false;
bool clockIsSet = false;
int clockOffsetMinutes = 0;
bool slotAnnounced[MAX_SLOTS] = {false};
char slotFiredStamp[MAX_SLOTS][17] = {};

void resetDryRun() {
  char stamp[17];
  bool haveStamp = formatLocalStamp(stamp, sizeof(stamp));
  const char* currentMinute = haveStamp ? stamp + 11 : "";

  for (int i = 0; i < MAX_SLOTS; i++) {
    bool alreadyLogged = haveStamp
      && i < scheduleCount
      && strcmp(scheduleSlots[i].time, currentMinute) == 0
      && strcmp(slotFiredStamp[i], stamp) == 0;
    slotAnnounced[i] = alreadyLogged;
  }
}

bool formatLocalTime(char* out, size_t size) {
  if (!clockIsSet || size < 9) {
    return false;
  }

  time_t localEpoch = time(nullptr) + (clockOffsetMinutes * 60L);
  struct tm parts;
  gmtime_r(&localEpoch, &parts);
  snprintf(out, size, "%02d:%02d:%02d", parts.tm_hour, parts.tm_min, parts.tm_sec);
  return true;
}

bool applyClock(long epoch, int offsetMinutes) {
  if (epoch < 1700000000L || offsetMinutes < -720 || offsetMinutes > 840) {
    return false;
  }

  struct timeval now;
  now.tv_sec = epoch;
  now.tv_usec = 0;
  if (settimeofday(&now, nullptr) != 0) {
    return false;
  }

  clockOffsetMinutes = offsetMinutes;
  clockIsSet = true;
  return true;
}

Preferences clockStore;
const char* CLOCK_NAMESPACE = "catclock";
char lastSavedMinute[6] = "";

void saveClock() {
  if (!clockIsSet) {
    return;
  }

  time_t epoch = time(nullptr);
  if (epoch < 1700000000L) {
    return;
  }

  clockStore.begin(CLOCK_NAMESPACE, false);
  clockStore.putUInt("epoch", (uint32_t)epoch);
  clockStore.putInt("offset", clockOffsetMinutes);
  clockStore.end();
}

void markSavedMinute() {
  char localTime[9];
  if (!formatLocalTime(localTime, sizeof(localTime))) {
    lastSavedMinute[0] = '\0';
    return;
  }

  memcpy(lastSavedMinute, localTime, 5);
  lastSavedMinute[5] = '\0';
}

void rememberClockMinute() {
  char localTime[9];
  if (!formatLocalTime(localTime, sizeof(localTime))) {
    return;
  }

  if (strncmp(lastSavedMinute, localTime, 5) == 0) {
    return;
  }

  memcpy(lastSavedMinute, localTime, 5);
  lastSavedMinute[5] = '\0';
  saveClock();
}

void restoreClock() {
  clockStore.begin(CLOCK_NAMESPACE, true);
  uint32_t epoch = clockStore.getUInt("epoch", 0);
  int offsetMinutes = clockStore.getInt("offset", 0);
  clockStore.end();

  if (!applyClock((long)epoch, offsetMinutes)) {
    return;
  }

  char localTime[9];
  formatLocalTime(localTime, sizeof(localTime));
  markSavedMinute();
  Serial.print("Clock restored to ");
  Serial.print(localTime);
  Serial.println(". Time spent off is not included.");
}

bool isValidTime(const char* value) {
  if (value == nullptr || strlen(value) != 5 || value[2] != ':') {
    return false;
  }

  for (int i = 0; i < 5; i++) {
    if (i == 2) {
      continue;
    }
    if (value[i] < '0' || value[i] > '9') {
      return false;
    }
  }

  int hour = (value[0] - '0') * 10 + (value[1] - '0');
  int minute = (value[3] - '0') * 10 + (value[4] - '0');
  return hour <= 23 && minute <= 59;
}

Preferences scheduleStore;
const char* SCHEDULE_NAMESPACE = "catfeeder";

void saveSchedule() {
  scheduleStore.begin(SCHEDULE_NAMESPACE, false);
  scheduleStore.putInt("count", scheduleCount);

  for (int i = 0; i < MAX_SLOTS; i++) {
    String timeKey = "time" + String(i);
    String compartmentKey = "comp" + String(i);
    if (i < scheduleCount) {
      scheduleStore.putString(timeKey.c_str(), scheduleSlots[i].time);
      scheduleStore.putInt(compartmentKey.c_str(), scheduleSlots[i].compartments);
    } else {
      scheduleStore.remove(timeKey.c_str());
      scheduleStore.remove(compartmentKey.c_str());
    }
  }

  scheduleStore.end();
  resetDryRun();
}

void clearStoredSchedule() {
  scheduleCount = 0;
  resetDryRun();
  scheduleStore.begin(SCHEDULE_NAMESPACE, false);
  scheduleStore.clear();
  scheduleStore.end();
}

void loadFiredStamps() {
  scheduleStore.begin(SCHEDULE_NAMESPACE, true);
  for (int i = 0; i < MAX_SLOTS; i++) {
    String key = "fired" + String(i);
    String value = scheduleStore.getString(key.c_str(), "");
    strncpy(slotFiredStamp[i], value.c_str(), sizeof(slotFiredStamp[i]) - 1);
    slotFiredStamp[i][sizeof(slotFiredStamp[i]) - 1] = '\0';
  }
  scheduleStore.end();
}

void rememberFiredStamp(int index, const char* stamp) {
  strncpy(slotFiredStamp[index], stamp, sizeof(slotFiredStamp[index]) - 1);
  slotFiredStamp[index][sizeof(slotFiredStamp[index]) - 1] = '\0';

  scheduleStore.begin(SCHEDULE_NAMESPACE, false);
  String key = "fired" + String(index);
  scheduleStore.putString(key.c_str(), slotFiredStamp[index]);
  scheduleStore.end();
}

bool formatLocalStamp(char* out, size_t size) {
  if (!clockIsSet || size < 17) {
    return false;
  }

  time_t localEpoch = time(nullptr) + (clockOffsetMinutes * 60L);
  struct tm parts;
  gmtime_r(&localEpoch, &parts);
  snprintf(
    out,
    size,
    "%04d-%02d-%02d %02d:%02d",
    parts.tm_year + 1900,
    parts.tm_mon + 1,
    parts.tm_mday,
    parts.tm_hour,
    parts.tm_min
  );
  return true;
}

void checkScheduleDryRun() {
  char stamp[17];
  if (!formatLocalStamp(stamp, sizeof(stamp))) {
    return;
  }

  const char* currentMinute = stamp + 11;

  for (int i = 0; i < scheduleCount; i++) {
    if (strcmp(scheduleSlots[i].time, currentMinute) != 0) {
      slotAnnounced[i] = false;
      continue;
    }

    if (slotAnnounced[i]) {
      continue;
    }

    slotAnnounced[i] = true;
    if (strcmp(slotFiredStamp[i], stamp) == 0) {
      Serial.print("Slot ");
      Serial.print(i);
      Serial.print(" already logged for ");
      Serial.print(stamp);
      Serial.println(". Motor not moved.");
      continue;
    }

    rememberFiredStamp(i, stamp);
    Serial.print("Would feed slot ");
    Serial.print(i);
    Serial.print(" at ");
    Serial.print(scheduleSlots[i].time);
    Serial.print(", compartments ");
    Serial.print(scheduleSlots[i].compartments);
    Serial.println(". Motor not moved.");
  }
}

void loadSchedule() {
  scheduleStore.begin(SCHEDULE_NAMESPACE, true);
  int count = scheduleStore.getInt("count", 0);
  FeedingSlot loaded[MAX_SLOTS];
  bool valid = count >= 0 && count <= MAX_SLOTS;

  for (int i = 0; valid && i < count; i++) {
    String timeKey = "time" + String(i);
    String compartmentKey = "comp" + String(i);
    String time = scheduleStore.getString(timeKey.c_str(), "");
    int compartments = scheduleStore.getInt(compartmentKey.c_str(), 0);

    if (!isValidTime(time.c_str()) || compartments < 1 || compartments > 3) {
      valid = false;
      break;
    }

    strncpy(loaded[i].time, time.c_str(), sizeof(loaded[i].time) - 1);
    loaded[i].time[sizeof(loaded[i].time) - 1] = '\0';
    loaded[i].compartments = compartments;
  }
  scheduleStore.end();

  if (!valid) {
    clearStoredSchedule();
    return;
  }

  for (int i = 0; i < count; i++) {
    scheduleSlots[i] = loaded[i];
  }
  scheduleCount = count;
}

bool storeSchedule(JsonArray feedings) {
  int count = feedings.size();
  if (count < 1 || count > MAX_SLOTS) {
    return false;
  }

  FeedingSlot nextSlots[MAX_SLOTS];

  for (int i = 0; i < count; i++) {
    const char* time = feedings[i]["time"] | "";
    int compartments = feedings[i]["compartments"] | 0;

    if (!isValidTime(time) || compartments < 1 || compartments > 3) {
      return false;
    }

    strncpy(nextSlots[i].time, time, sizeof(nextSlots[i].time) - 1);
    nextSlots[i].time[sizeof(nextSlots[i].time) - 1] = '\0';
    nextSlots[i].compartments = compartments;
  }

  for (int i = 0; i < count; i++) {
    scheduleSlots[i] = nextSlots[i];
  }
  scheduleCount = count;
  saveSchedule();
  return true;
}

void connectToWiFi() {
  if (WiFi.status() == WL_CONNECTED) {
    if (!wifiAnnounced) {
      Serial.println();
      Serial.println("WiFi connected!");
      Serial.print("ESP32 IP: ");
      Serial.println(WiFi.localIP());
      wifiAnnounced = true;
    }
    return;
  }

  wifiAnnounced = false;
  unsigned long now = millis();
  if (lastWifiAttempt != 0 && now - lastWifiAttempt < 5000) {
    return;
  }
  lastWifiAttempt = now;
  Serial.println("Connecting to WiFi...");
  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
}

void publishResult(const char* commandId, const char* command, const char* result, const char* status) {
  JsonDocument doc;
  if (commandId[0] != '\0') {
    doc["command_id"] = commandId;
  }
  if (command[0] != '\0') {
    doc["command"] = command;
  }
  doc["result"] = result;
  doc["status"] = status;
  char buffer[256];
  serializeJson(doc, buffer, sizeof(buffer));
  mqttClient.publish(TOPIC_COMMAND_RESULT, buffer);
}

void publishScheduleResult(const char* commandId, const char* command, const char* result, const char* status) {
  JsonDocument doc;

  if (commandId[0] != '\0') {
    doc["command_id"] = commandId;
  }
  doc["command"] = command;
  doc["result"] = result;
  doc["status"] = status;
  doc["stored_count"] = scheduleCount;

  JsonArray feedings = doc["feedings"].to<JsonArray>();
  for (int i = 0; i < scheduleCount; i++) {
    JsonObject slot = feedings.add<JsonObject>();
    slot["time"] = scheduleSlots[i].time;
    slot["compartments"] = scheduleSlots[i].compartments;
  }

  char buffer[512];
  size_t written = serializeJson(doc, buffer, sizeof(buffer));
  if (written == 0) {
    Serial.println("Schedule result did not fit in the buffer");
    return;
  }

  mqttClient.publish(TOPIC_COMMAND_RESULT, buffer);
}

void publishTimeResult(const char* commandId, const char* result, const char* status) {
  JsonDocument doc;
  char localTime[9];

  if (commandId[0] != '\0') {
    doc["command_id"] = commandId;
  }
  doc["command"] = "sync_time";
  doc["result"] = result;
  doc["status"] = status;
  if (formatLocalTime(localTime, sizeof(localTime))) {
    doc["local_time"] = localTime;
    doc["offset_minutes"] = clockOffsetMinutes;
  }

  char buffer[256];
  serializeJson(doc, buffer, sizeof(buffer));
  mqttClient.publish(TOPIC_COMMAND_RESULT, buffer);
}

void publishStatusResult(const char* commandId) {
  JsonDocument doc;
  char localTime[9];

  if (commandId[0] != '\0') {
    doc["command_id"] = commandId;
  }
  doc["command"] = "get_status";
  doc["result"] = "ok";
  doc["status"] = "success";
  doc["stored_count"] = scheduleCount;
  if (formatLocalTime(localTime, sizeof(localTime))) {
    doc["local_time"] = localTime;
  }

  char buffer[256];
  serializeJson(doc, buffer, sizeof(buffer));
  mqttClient.publish(TOPIC_COMMAND_RESULT, buffer);
}

void handleCommand(char* topic, byte* payload, unsigned int length) {
  Serial.print("Command received on topic: ");
  Serial.println(topic);
  Serial.print("Payload: ");
  Serial.write(payload, length);
  Serial.println();
  JsonDocument doc;
  if (deserializeJson(doc, payload, length)) {
    publishResult("", "", "invalid_json", "error");
    return;
  }
  const char* commandId = doc["command_id"] | "";
  const char* command = doc["command"] | "";
  if (strcmp(command, "ping") == 0) {
    publishResult(commandId, command, "pong", "success");
  } else if (strcmp(command, "feed_test") == 0) {
    publishResult(commandId, command, "received", "success");
  } else if (strcmp(command, "dispense_food") == 0) {
    if (!doc["compartments"].is<int>()) {
      publishResult(commandId, command, "invalid_feed", "error");
      return;
    }
    int compartments = doc["compartments"].as<int>();
    if (compartments < 1 || compartments > 3) {
      publishResult(commandId, command, "invalid_feed", "error");
      return;
    }
    Serial.print("Would dispense ");
    Serial.print(compartments);
    Serial.println(" compartments. Motor not moved.");
    publishResult(commandId, command, "logged", "success");
  } else if (strcmp(command, "pump_water") == 0) {
    if (!doc["duration_ms"].is<int>()) {
      publishResult(commandId, command, "invalid_water", "error");
      return;
    }
    int durationMs = doc["duration_ms"].as<int>();
    if (durationMs < 1000 || durationMs > 30000) {
      publishResult(commandId, command, "invalid_water", "error");
      return;
    }
    Serial.print("Would pump water for ");
    Serial.print(durationMs);
    Serial.println(" ms. Pump not moved.");
    publishResult(commandId, command, "logged", "success");
  } else if (strcmp(command, "stop_all") == 0) {
    Serial.println("Would stop all actuators. Nothing moved.");
    publishResult(commandId, command, "logged", "success");
  } else if (strcmp(command, "get_status") == 0) {
    char localTime[9] = "";
    formatLocalTime(localTime, sizeof(localTime));
    Serial.print("Status stored_count ");
    Serial.print(scheduleCount);
    Serial.print(", local_time ");
    Serial.println(localTime[0] == '\0' ? "unset" : localTime);
    publishStatusResult(commandId);
  } else if (strcmp(command, "set_schedule") == 0) {
    if (!doc["feedings"].is<JsonArray>() || !storeSchedule(doc["feedings"].as<JsonArray>())) {
      publishScheduleResult(commandId, command, "invalid_schedule", "error");
      return;
    }
    publishScheduleResult(commandId, command, "stored", "success");
  } else if (strcmp(command, "clear_schedule") == 0) {
    clearStoredSchedule();
    publishScheduleResult(commandId, command, "cleared", "success");
  } else if (strcmp(command, "sync_time") == 0) {
    if (!doc["epoch"].is<int>() || !doc["offset_minutes"].is<int>()) {
      publishResult(commandId, command, "invalid_time", "error");
      return;
    }
    if (!applyClock(doc["epoch"].as<long>(), doc["offset_minutes"].as<int>())) {
      publishResult(commandId, command, "invalid_time", "error");
      return;
    }
    char localTime[9];
    formatLocalTime(localTime, sizeof(localTime));
    saveClock();
    markSavedMinute();
    Serial.print("Clock set to ");
    Serial.println(localTime);
    publishTimeResult(commandId, "set", "success");
  } else {
    publishResult(commandId, command, "unknown_command", "error");
  }
}

void connectToMQTT() {
  if (WiFi.status() != WL_CONNECTED || mqttClient.connected()) {
    return;
  }

  unsigned long now = millis();
  if (lastMqttAttempt != 0 && now - lastMqttAttempt < 3000) {
    return;
  }
  lastMqttAttempt = now;

  Serial.print("Connecting to MQTT broker... ");
  String clientId = "catfeeder-esp32-";
  clientId += String((uint32_t)ESP.getEfuseMac(), HEX);

  bool connected;
  if (MQTT_USERNAME[0] == '\0') {
    connected = mqttClient.connect(clientId.c_str());
  } else {
    connected = mqttClient.connect(
      clientId.c_str(),
      MQTT_USERNAME,
      MQTT_PASSWORD
    );
  }

  if (connected) {
    Serial.println("connected!");
    mqttClient.subscribe(TOPIC_COMMANDS);
    Serial.print("Subscribed to: ");
    Serial.println(TOPIC_COMMANDS);
    mqttClient.publish(TOPIC_STATUS, "online");
    mqttClient.publish(TOPIC_TELEMETRY, "ESP32 connected to MQTT broker");
    return;
  }

  Serial.print("failed, rc=");
  Serial.println(mqttClient.state());
}

void setup() {
  Serial.begin(115200);
  delay(1000);

  Serial.println("Cat Feeder ESP32 MQTT Command Test");

  loadSchedule();
  loadFiredStamps();
  restoreClock();
  Serial.print("Loaded schedule slots: ");
  Serial.println(scheduleCount);

  connectToWiFi();

  mqttClient.setBufferSize(512);
  mqttClient.setServer(MQTT_SERVER, MQTT_PORT);
  mqttClient.setCallback(handleCommand);

  connectToMQTT();
}

void loop() {
  connectToWiFi();
  connectToMQTT();
  mqttClient.loop();
  checkScheduleDryRun();
  rememberClockMinute();

  unsigned long now = millis();

  if (mqttClient.connected() && now - lastPublish > 60000) {
    lastPublish = now;

    String message = "{";
    message += "\"device\":\"catfeeder-esp32\",";
    message += "\"event\":\"heartbeat\",";
    message += "\"uptime_ms\":";
    message += String(millis());
    message += ",\"stored_count\":";
    message += String(scheduleCount);
    char localTime[9];
    if (formatLocalTime(localTime, sizeof(localTime))) {
      message += ",\"local_time\":\"";
      message += localTime;
      message += "\"";
    }
    message += "}";

    mqttClient.publish(TOPIC_TELEMETRY, message.c_str());

    Serial.print("Published telemetry: ");
    Serial.println(message);
  }

  delay(50);
}