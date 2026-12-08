// TB6612FNG Pin Mapping (3.3V Logic)
const int PWMA = 5; // Left Motors PWM
const int AIN1 = 7; // Left Motors Dir 1
const int AIN2 = 6; // Left Motors Dir 2

const int PWMB = 17; // Right Motors PWM
const int BIN1 = 15; // Right Motors Dir 1
const int BIN2 = 16; // Right Motors Dir 2

// Safety cap: 190/255 (~75%) limits an 8.4V full 2S LiPo to ~6.3V effective
const int MAX_THROTTLE = 190;
const int TEST_SPEED   = 140; // ~55% duty cycle for quick key tests

void setChannel(int pwmPin, int in1Pin, int in2Pin, int speed) {
  if (speed > 0) {
    digitalWrite(in1Pin, HIGH);
    digitalWrite(in2Pin, LOW);
    analogWrite(pwmPin, speed);
  } else if (speed < 0) {
    digitalWrite(in1Pin, LOW);
    digitalWrite(in2Pin, HIGH);
    analogWrite(pwmPin, abs(speed));
  } else {
    // Active short-brake
    digitalWrite(in1Pin, LOW);
    digitalWrite(in2Pin, LOW);
    analogWrite(pwmPin, 0);
  }
}

void setDrive(int leftSpeed, int rightSpeed) {
  leftSpeed  = constrain(leftSpeed,  -MAX_THROTTLE, MAX_THROTTLE);
  rightSpeed = constrain(rightSpeed, -MAX_THROTTLE, MAX_THROTTLE);

  setChannel(PWMA, AIN1, AIN2, leftSpeed);
  setChannel(PWMB, BIN1, BIN2, rightSpeed);

  Serial.print("Applied PWM -> Left: ");
  Serial.print(leftSpeed);
  Serial.print(" | Right: ");
  Serial.println(rightSpeed);
}

void printHelp() {
  Serial.println("\n--- TB6612 UART Test Ready (Max PWM capped at 190) ---");
  Serial.println("Commands:");
  Serial.println("  f          : Forward both sides at test speed");
  Serial.println("  b          : Reverse both sides at test speed");
  Serial.println("  s or 0     : Stop / brake both sides");
  Serial.println("  l <val>    : Left side only  (-190 to 190, e.g. 'l 150')");
  Serial.println("  r <val>    : Right side only (-190 to 190, e.g. 'r -150')");
  Serial.println("  <L>,<R>    : Both sides custom (e.g. '160,-160')");
}

void setup() {
  Serial.begin(115200);

  pinMode(PWMA, OUTPUT);
  pinMode(AIN1, OUTPUT);
  pinMode(AIN2, OUTPUT);
  pinMode(PWMB, OUTPUT);
  pinMode(BIN1, OUTPUT);
  pinMode(BIN2, OUTPUT);

  setDrive(0, 0);
  delay(500);
  printHelp();
}

void loop() {
  if (!Serial.available()) return;

  String cmd = Serial.readStringUntil('\n');
  cmd.trim();
  cmd.toLowerCase();
  if (cmd.length() == 0) return;

  if (cmd == "s" || cmd == "0" || cmd == "stop") {
    setDrive(0, 0);
  } else if (cmd == "f") {
    setDrive(TEST_SPEED, TEST_SPEED);
  } else if (cmd == "b") {
    setDrive(-TEST_SPEED, -TEST_SPEED);
  } else if (cmd.startsWith("l ")) {
    int val = cmd.substring(2).toInt();
    setDrive(val, 0);
  } else if (cmd.startsWith("r ")) {
    int val = cmd.substring(2).toInt();
    setDrive(0, val);
  } else if (cmd.indexOf(',') > 0) {
    int commaIdx = cmd.indexOf(',');
    int leftVal  = cmd.substring(0, commaIdx).toInt();
    int rightVal = cmd.substring(commaIdx + 1).toInt();
    setDrive(leftVal, rightVal);
  } else {
    Serial.println("Unknown command.");
    printHelp();
  }
}