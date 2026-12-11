#ifndef MQTT_SERVICE_H
#define MQTT_SERVICE_H

#include <stdint.h>

int mqtt_service_connect(const char *broker_ip, uint16_t port);
int mqtt_service_process(void);
int mqtt_service_subscribe(const char *topic);

#endif