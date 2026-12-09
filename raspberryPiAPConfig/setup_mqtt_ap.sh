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