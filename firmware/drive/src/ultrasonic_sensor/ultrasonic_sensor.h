#ifndef ULTRASONIC_SENSOR_H
#define ULTRASONIC_SENSOR_H

#include <stdint.h>

int ultrasonic_sensor_init(void);
int ultrasonic_sensor_read_mm(int32_t *distance_mm);

#endif
