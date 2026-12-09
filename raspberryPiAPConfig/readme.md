# Raspberry Pi Standalone MQTT Broker & Access Point Setup

This guide configures a headless Raspberry Pi to automatically broadcast a Wi-Fi hotspot (`MQTTAccessPoint`) and run an Eclipse Mosquitto MQTT broker (`192.168.4.1:1883`) on boot with no Ethernet cable or router required.

---

## Network & Broker Overview

| Setting | Value |
| --- | --- |
| **Wi-Fi SSID** | `MQTTAccessPoint` |
| **Wi-Fi Password** | `DemoPass1234` |
| **Pi / MQTT Broker IP** | `192.168.4.1` |
| **MQTT Port** | `1883` (anonymous local access enabled) |
| **Wired Ethernet IP (optional)** | `192.168.137.50` |

---

## 1. Prerequisites

* SSH access to the Raspberry Pi (`ssh <username>@192.168.137.50` over Ethernet, or via existing Wi-Fi).
* **Temporary internet access on the Pi** during initial setup so `apt` can download `mosquitto`, `mosquitto-clients`, and `dnsmasq-base`. Once installed, the Pi operates completely offline.

---

## 2. The Setup Script (`setup_mqtt_ap.sh`)

Save the following script on your computer (or create it directly on the Pi with `nano ~/setup_mqtt_ap.sh`):

```bash
#!/usr/bin/env bash
set -euo pipefail

# --- Configuration ---
SSID="MQTTAccessPoint"
WIFI_PASS="DemoPass1234"   # Minimum 8 characters
AP_IP="192.168.4.1"
COUNTRY="US"
# ---------------------

if [[ $EUID -ne 0 ]]; then
  echo "Run this script with sudo: sudo bash $0"
  exit 1
fi

echo "[1/4] Installing Mosquitto and NetworkManager DHCP support..."
export DEBIAN_FRONTEND=noninteractive
apt-get update -qq
apt-get install -y -qq mosquitto mosquitto-clients dnsmasq-base

echo "[2/4] Configuring Mosquitto to listen on all interfaces at boot..."
cat << 'EOF' > /etc/mosquitto/conf.d/local.conf
listener 1883 0.0.0.0
allow_anonymous true
EOF
systemctl enable mosquitto
systemctl restart mosquitto

echo "[3/4] Configuring persistent Wi-Fi Access Point (${SSID})..."
raspi-config nonint do_wifi_country "$COUNTRY"
rfkill unblock wifi
nmcli radio wifi on

nmcli con delete "$SSID" 2>/dev/null || true
nmcli con add type wifi ifname wlan0 mode ap con-name "$SSID" ssid "$SSID" autoconnect yes
nmcli con modify "$SSID" \
  connection.autoconnect-priority 100 \
  wifi.band bg \
  wifi.channel 6 \
  802-11-wireless.powersave 2 \
  wifi-sec.key-mgmt wpa-psk \
  wifi-sec.psk "$WIFI_PASS" \
  ipv4.method shared \
  ipv4.addresses "${AP_IP}/24" \
  ipv6.method disabled

nmcli con up "$SSID"
sleep 2

echo "[4/4] Verifying Mosquitto and Access Point..."
systemctl is-active --quiet mosquitto
ip -4 addr show wlan0 | grep -q "$AP_IP"

(sleep 1 && mosquitto_pub -h "$AP_IP" -t "setup/check" -m "broker-ok") &
MSG=$(mosquitto_sub -h "$AP_IP" -t "setup/check" -C 1 -W 5)

echo ""
echo "=== SETUP COMPLETE ==="
echo "Wi-Fi SSID:  $SSID"
echo "Wi-Fi Pass:  $WIFI_PASS"
echo "Broker IP:   $AP_IP"
echo "Broker Port: 1883"
echo "Self-Test:   $MSG"

```

---

## 3. Transfer and Run the Script

1. **Copy the script to the Pi** from your local terminal (PowerShell / Bash):
```bash
scp setup_mqtt_ap.sh <username>@192.168.137.50:~/

```


2. **SSH into the Pi, fix line endings, make executable, and run:**
```bash
ssh <username>@192.168.137.50
sed -i 's/\r$//' ~/setup_mqtt_ap.sh
chmod +x ~/setup_mqtt_ap.sh
sudo ~/setup_mqtt_ap.sh

```


Confirm the output ends with `=== SETUP COMPLETE ===` and `Self-Test: broker-ok`.
3. **Prevent previously saved Wi-Fi networks from overriding the hotspot on boot (recommended):**
```bash
sudo nmcli con modify "<SAVED_WIFI_SSID>" connection.autoconnect no

```


*(Replace `"<SAVED_WIFI_SSID>"` with any saved Wi-Fi profile name shown in `nmcli con show`.)*

---

## 4. Standalone Boot & Verification

1. **Shut down the Pi cleanly and disconnect Ethernet:**
```bash
sudo shutdown -h now

```


Unplug the Ethernet cable, then power the Pi using only your power brick. Wait ~45 seconds for boot.
2. **Connect to `MQTTAccessPoint`:**
Join **`MQTTAccessPoint`** (password: `DemoPass1234`) from your laptop or microcontroller (e.g., ESP32-S3).
3. **Manage wirelessly via SSH (optional):**
```bash
ssh <username>@192.168.4.1

```


4. **Monitor or test MQTT messages live:**
```bash
# Subscribe to all topics
mosquitto_sub -h 192.168.4.1 -t "#" -v

# Publish a test command
mosquitto_pub -h 192.168.4.1 -t "test/topic" -m "hello"

```