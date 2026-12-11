#include "motor_controller.h"

#include <errno.h>
#include <stdlib.h>
#include <stdint.h>

#include <zephyr/device.h>
#include <zephyr/devicetree.h>
#include <zephyr/drivers/gpio.h>
#include <zephyr/drivers/pwm.h>

#define USER_NODE DT_PATH(zephyr_user)

#define MOTOR_TARGET_VOLTAGE_MV 6000

static uint32_t motor_max_duty_percent = 0;

static const struct gpio_dt_spec ain1 = GPIO_DT_SPEC_GET(USER_NODE, ain1_gpios);
static const struct gpio_dt_spec ain2 = GPIO_DT_SPEC_GET(USER_NODE, ain2_gpios);

static const struct gpio_dt_spec bin1 = GPIO_DT_SPEC_GET(USER_NODE, bin1_gpios);
static const struct gpio_dt_spec bin2 = GPIO_DT_SPEC_GET(USER_NODE, bin2_gpios);

static const struct pwm_dt_spec left_pwm = PWM_DT_SPEC_GET_BY_NAME(USER_NODE, left);
static const struct pwm_dt_spec right_pwm = PWM_DT_SPEC_GET_BY_NAME(USER_NODE, right);

int motor_controller_init(void)
{
    if (!gpio_is_ready_dt(&ain1) || !gpio_is_ready_dt(&ain2) || !gpio_is_ready_dt(&bin1) || !gpio_is_ready_dt(&bin2) || !pwm_is_ready_dt(&left_pwm) || !pwm_is_ready_dt(&right_pwm))
    {
        return -ENODEV;
    }

    int ret;

    ret = gpio_pin_configure_dt(&ain1, GPIO_OUTPUT_INACTIVE);
    if (ret < 0)
        return ret;

    ret = gpio_pin_configure_dt(&ain2, GPIO_OUTPUT_INACTIVE);
    if (ret < 0)
        return ret;

    ret = gpio_pin_configure_dt(&bin1, GPIO_OUTPUT_INACTIVE);
    if (ret < 0)
        return ret;

    ret = gpio_pin_configure_dt(&bin2, GPIO_OUTPUT_INACTIVE);
    if (ret < 0)
        return ret;

    return motor_drive(0, 0);
}

int motor_set_battery_voltage(int32_t voltage_mv)
{
    if (voltage_mv <= 0)
    {
        return -EINVAL;
    }

    motor_max_duty_percent = MIN(MOTOR_TARGET_VOLTAGE_MV * 100U / (uint32_t)voltage_mv, 100U);

    return 0;
}

int motor_drive(int left, int right)
{
    if (left < -100 || left > 100 || right < -100 || right > 100)
    {
        return -EINVAL;
    }

    int channel_a = right;
    int channel_b = left;

    int ret;

    ret = pwm_set_pulse_dt(&left_pwm, 0);
    if (ret < 0)
        return ret;

    ret = pwm_set_pulse_dt(&right_pwm, 0);
    if (ret < 0)
        return ret;

    ret = gpio_pin_set_dt(&ain1, 0);
    if (ret < 0)
        return ret;

    ret = gpio_pin_set_dt(&ain2, 0);
    if (ret < 0)
        return ret;

    ret = gpio_pin_set_dt(&bin1, 0);
    if (ret < 0)
        return ret;

    ret = gpio_pin_set_dt(&bin2, 0);
    if (ret < 0)
        return ret;

    ret = gpio_pin_set_dt(&ain1, channel_a > 0);
    if (ret < 0)
        return ret;

    ret = gpio_pin_set_dt(&ain2, channel_a < 0);
    if (ret < 0)
        return ret;

    ret = gpio_pin_set_dt(&bin1, channel_b > 0);
    if (ret < 0)
        return ret;

    ret = gpio_pin_set_dt(&bin2, channel_b < 0);
    if (ret < 0)
        return ret;

    uint32_t pulse_a = (uint64_t)left_pwm.period * abs(channel_a) * motor_max_duty_percent / 10000U;
    uint32_t pulse_b = (uint64_t)right_pwm.period * abs(channel_b) * motor_max_duty_percent / 10000U;

    ret = pwm_set_pulse_dt(&left_pwm, pulse_a);
    if (ret < 0)
        return ret;

    ret = pwm_set_pulse_dt(&right_pwm, pulse_b);
    if (ret < 0)
        return ret;

    return 0;
}
