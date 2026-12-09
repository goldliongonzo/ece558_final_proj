#!/usr/bin/env bash
set -euo pipefail

AP_CON_NAME="MQTTAccessPoint"
AP_SSID="MQTTAccessPoint"
AP_PASS="DemoPass1234"
AP_IP="192.168.4.1/24"
WIFI_IFACE="wlan0"

echo "[1/4] Installing Mosquitto broker and clients..."
sudo apt-get update -qq
sudo apt-get install -y mosquitto mosquitto-clients

echo "[2/4] Configuring Mosquitto for open local access on port 1883..."
sudo mkdir -p /etc/mosquitto/conf.d
cat << 'EOF' | sudo tee /etc/mosquitto/conf.d/local_ap.conf > /dev/null
listener 1883 0.0.0.0
allow_anonymous true
EOF
sudo systemctl enable mosquitto
sudo systemctl restart mosquitto

echo "[3/4] Configuring NetworkManager 2.4 GHz WPA2-CCMP hotspot..."
sudo nmcli radio wifi on

# Remove existing profile if re-running so settings apply cleanly
if nmcli -t -f NAME con show | grep -qx "$AP_CON_NAME"; then
  sudo nmcli con delete "$AP_CON_NAME"
fi

sudo nmcli con add type wifi ifname "$WIFI_IFACE" con-name "$AP_CON_NAME" autoconnect yes ssid "$AP_SSID"
sudo nmcli con modify "$AP_CON_NAME" \
  connection.autoconnect-priority 100 \
  802-11-wireless.mode ap \
  802-11-wireless.band bg \
  802-11-wireless.channel 6 \
  ipv4.method shared \
  ipv4.addresses "$AP_IP" \
  ipv6.method ignore \
  wifi-sec.key-mgmt wpa-psk \
  wifi-sec.psk "$AP_PASS" \
  wifi-sec.proto rsn \
  wifi-sec.pairwise ccmp \
  wifi-sec.group ccmp \
  wifi-sec.pmf 1

echo "[4/4] Applying SSH QoS fix for hotspot stability..."
sudo mkdir -p /etc/ssh/sshd_config.d
printf "IPQoS none\nUseDNS no\n" | sudo tee /etc/ssh/sshd_config.d/99-ap-fix.conf > /dev/null
sudo systemctl reload ssh

echo "Starting hotspot..."
sudo nmcli con up "$AP_CON_NAME"

echo "Done! Active AP settings:"
nmcli -f 802-11-wireless.band,802-11-wireless.channel,wifi-sec.key-mgmt,wifi-sec.proto,wifi-sec.pairwise,wifi-sec.pmf con show "$AP_CON_NAME"