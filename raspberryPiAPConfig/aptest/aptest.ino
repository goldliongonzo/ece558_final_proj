#include <WiFi.h>
#include "mqtt_client.h"

const char* WIFI_SSID   = "MQTTAccessPoint";
const char* WIFI_PASS   = "DemoPass1234";
const char* MQTT_URI    = "mqtt://192.168.4.1:1883";
const char* TOPIC       = "rccar/control";

// Lonely Binary ESP32-S3 Gold Edition onboard WS2812 RGB LED
#define RGB_PIN 48

esp_mqtt_client_handle_t mqttClient = nullptr;
volatile bool mqttConnected = false;
volatile unsigned long purpleUntil = 0;

const char* testCommands[] = {"FORWARD", "LEFT", "RIGHT", "STOP"};
int cmdIndex = 0;
unsigned long lastSend = 0;

void setLed(uint8_t r, uint8_t g, uint8_t b) {
#if ESP_ARDUINO_VERSION_MAJOR >= 3
  rgbLedWrite(RGB_PIN, r, g, b);
#else
  neopixelWrite(RGB_PIN, r, g, b);
#endif
}

static void mqttEventHandler(void* handlerArgs, esp_event_base_t base, int32_t eventId, void* eventData) {
  esp_mqtt_event_handle_t event = (esp_mqtt_event_handle_t)eventData;

  switch ((esp_mqtt_event_id_t)eventId) {
    case MQTT_EVENT_CONNECTED:
      mqttConnected = true;
      Serial.println("MQTT connected!");
      esp_mqtt_client_subscribe(event->client, TOPIC, 0);
      break;

    case MQTT_EVENT_DISCONNECTED:
      mqttConnected = false;
      Serial.println("MQTT disconnected.");
      break;

    case MQTT_EVENT_DATA: {
      String topicStr(event->topic, event->topic_len);
      String msgStr(event->data, event->data_len);
      Serial.printf("Received [%s]: %s\n", topicStr.c_str(), msgStr.c_str());

      if (msgStr == "OVERRIDE") {
        purpleUntil = millis() + 3000;
      }
      break;
    }

    default:
      break;
  }
}

void startMqtt() {
  esp_mqtt_client_config_t mqttCfg = {};
#if ESP_ARDUINO_VERSION_MAJOR >= 3
  mqttCfg.broker.address.uri = MQTT_URI;
#else
  mqttCfg.uri = MQTT_URI;
#endif

  mqttClient = esp_mqtt_client_init(&mqttCfg);
  esp_mqtt_client_register_event(mqttClient, MQTT_EVENT_ANY, mqttEventHandler, nullptr);
  esp_mqtt_client_start(mqttClient);
}

void setup() {
  Serial.begin(115200);
  delay(500);

  setLed(60, 0, 0);  // Red = connecting to Wi-Fi
  setLed(60, 0, 0);  // Red = connecting to Wi-Fi
WiFi.persistent(false);
WiFi.mode(WIFI_STA);
WiFi.disconnect(true, true);  // Wipe stale NVS Wi-Fi credentials
delay(200);
WiFi.setTxPower(WIFI_POWER_11dBm);  // Prevent S3 RF calibration brownouts
WiFi.setSleep(false);

WiFi.onEvent([](WiFiEvent_t event, WiFiEventInfo_t info) {
  if (event == ARDUINO_EVENT_WIFI_STA_DISCONNECTED) {
    Serial.printf("\n[Wi-Fi Drop] Reason code: %d\n", info.wifi_sta_disconnected.reason);
  }
});

int n = WiFi.scanNetworks();
Serial.printf("Scan found %d networks:\n", n);
for (int i = 0; i < n; i++) {
  Serial.printf("  %s (RSSI: %d, ch: %d)\n", WiFi.SSID(i).c_str(), WiFi.RSSI(i), WiFi.channel(i));
}
WiFi.setMinSecurity(WIFI_AUTH_OPEN);
WiFi.begin(WIFI_SSID, WIFI_PASS);
Serial.print("Connecting to Wi-Fi");
while (WiFi.status() != WL_CONNECTED) {
  delay(500);
  Serial.print(".");
}
Serial.print("\nWi-Fi connected! IP: ");
Serial.println(WiFi.localIP());
  startMqtt();
}

void loop() {
  if (WiFi.status() != WL_CONNECTED) {
    setLed(60, 0, 0);
    return;
  }

  if (!mqttConnected) {
    setLed(60, 40, 0);
    return;
  }

  // Keep solid purple active if OVERRIDE was received recently
  if (millis() < purpleUntil) {
    setLed(60, 0, 60);
    return;
  }

  if (millis() - lastSend >= 2000) {
    lastSend = millis();
    const char* cmd = testCommands[cmdIndex];
    cmdIndex = (cmdIndex + 1) % 4;

    esp_mqtt_client_publish(mqttClient, TOPIC, cmd, 0, 0, 0);
    Serial.printf("Published: %s\n", cmd);

    // Brief blue flash on publish, then back to green
    setLed(0, 0, 80);
    delay(200);
  }

  setLed(0, 60, 0);  // Green = connected and healthy
}