#ifndef BATTERY_MONITOR_H
#define BATTERY_MONITOR_H

#include <stdint.h>

int battery_monitor_init(void);
int battery_monitor_read_mv(int32_t *voltage_mv);

#endif
