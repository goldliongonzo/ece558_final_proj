// HC-SR04 + SNx4AHCT125 Bench Test (Standard ESP32 Control Node)
const int TRIG_PIN = 18; // -> SNx4AHCT125 1A (Pin 2), 1Y (Pin 3) -> HC-SR04 TRIG
const int ECHO_PIN = 46; // <- Voltage Divider Junction (1k / 2k) <- HC-SR04 ECHO

const unsigned long ECHO_TIMEOUT_US = 30000; // 30 ms (~5.1 m max, prevents loop stall)

float readDistanceCm() {
  // Ensure clean low state before firing 10 us trigger pulse
  digitalWrite(TRIG_PIN, LOW);
  delayMicroseconds(4);
  digitalWrite(TRIG_PIN, HIGH);
  delayMicroseconds(10);
  digitalWrite(TRIG_PIN, LOW);

  unsigned long durationUs = pulseIn(ECHO_PIN, HIGH, ECHO_TIMEOUT_US);
  if (durationUs == 0) {
    return -1.0f; // Timeout / out of range
  }

  // Speed of sound ~0.0343 cm/us (divide by 2 for round-trip)
  return (durationUs * 0.0343f) * 0.5f;
}

void setup() {
  Serial.begin(115200);
  pinMode(TRIG_PIN, OUTPUT);
  pinMode(ECHO_PIN, INPUT);
  digitalWrite(TRIG_PIN, LOW);

  delay(500);
  Serial.println("\n=== HC-SR04 + SNx4AHCT125 Bench Test ===");
}

void loop() {
  float cm = readDistanceCm();

  if (cm < 0.0f) {
    Serial.println("Distance: Out of range (timeout)");
  } else {
    float inches = cm / 2.54f;
    Serial.printf("Distance: %6.1f cm  |  %5.1f in\n", cm, inches);
  }

  delay(100); // >= 60 ms between pings avoids residual acoustic echoes
}