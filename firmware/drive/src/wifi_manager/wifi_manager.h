#ifndef WIFI_MANAGER_H
#define WIFI_MANAGER_H

int wifi_connect(const char *ssid, const char *password);
int wifi_manager_wait_for_ip(void);

#endif
