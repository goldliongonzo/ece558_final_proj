#include <WiFi.h>

// Replace with your 2.4 GHz Wi-Fi credentials
const char* WIFI_SSID = "";
const char* WIFI_PASS = "";

unsigned long lastStatusMs = 0;

void connectWiFi() {
  WiFi.mode(WIFI_STA);
  WiFi.disconnect(true);
  delay(100);

  Serial.print("Connecting to ");
  Serial.println(WIFI_SSID);
  WiFi.begin(WIFI_SSID, WIFI_PASS);

  unsigned long startAttempt = millis();
  while (WiFi.status() != WL_CONNECTED && millis() - startAttempt < 15000) {
    delay(500);
    Serial.print(".");
  }
  Serial.println();

  if (WiFi.status() == WL_CONNECTED) {
    Serial.println("=== Wi-Fi Hardware Verified ===");
    Serial.print("Chip Model  : ");
    Serial.println(ESP.getChipModel());
    Serial.print("MAC Address : ");
    Serial.println(WiFi.macAddress());
    Serial.print("IP Address  : ");
    Serial.println(WiFi.localIP());
    Serial.print("Signal      : ");
    Serial.print(WiFi.RSSI());
    Serial.println(" dBm");
  } else {
    Serial.print("Connection failed. Status code: ");
    Serial.println(WiFi.status());
    Serial.println("Check that your network is 2.4 GHz and credentials are exact.");
  }
}

void setup() {
  Serial.begin(115200);
  delay(1500); // Gives USB serial monitor time to attach on ESP32-S3
  Serial.println("\n--- ESP32 Wi-Fi Radio & Antenna Test ---");
  connectWiFi();
}

void loop() {
  if (WiFi.status() != WL_CONNECTED) {
    delay(3000);
    connectWiFi();
    return;
  }

  // Print live signal strength every 3 seconds to verify antenna health
  if (millis() - lastStatusMs >= 3000) {
    lastStatusMs = millis();
    Serial.print("[");
    Serial.print(ESP.getChipModel());
    Serial.print("] IP: ");
    Serial.print(WiFi.localIP());
    Serial.print(" | Signal: ");
    Serial.print(WiFi.RSSI());
    Serial.println(" dBm");
  }
}