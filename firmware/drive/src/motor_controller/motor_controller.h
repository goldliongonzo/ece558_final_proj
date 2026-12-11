#ifndef MOTOR_CONTROLLER_H
#define MOTOR_CONTROLLER_H

#include <stdint.h>

int motor_controller_init(void);
int motor_set_battery_voltage(int32_t voltage_mv);
int motor_drive(int left, int right);

#endif
