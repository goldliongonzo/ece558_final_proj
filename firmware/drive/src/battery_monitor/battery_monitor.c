#include "battery_monitor.h"

#include <errno.h>
#include <stdint.h>

#include <zephyr/device.h>
#include <zephyr/devicetree.h>
#include <zephyr/drivers/adc.h>

#define USER_NODE DT_PATH(zephyr_user)

#define R_TOP_KOHM 22
#define R_BOTTOM_KOHM 10

static const struct adc_dt_spec battery_adc = ADC_DT_SPEC_GET_BY_IDX(USER_NODE, 0);

int battery_monitor_init(void)
{
    if (!adc_is_ready_dt(&battery_adc))
    {
        return -ENODEV;
    }

    return adc_channel_setup_dt(&battery_adc);
}

int battery_monitor_read_mv(int32_t *voltage_mv)
{
    if (voltage_mv == NULL)
    {
        return -EINVAL;
    }

    int16_t sample = 0;

    struct adc_sequence sequence = {
        .buffer = &sample,
        .buffer_size = sizeof(sample),
    };

    int ret = adc_sequence_init_dt(&battery_adc, &sequence);

    if (ret < 0)
    {
        return ret;
    }

    ret = adc_read_dt(&battery_adc, &sequence);

    if (ret < 0)
    {
        return ret;
    }

    int32_t adc_mv = sample;

    ret = adc_raw_to_millivolts_dt(&battery_adc, &adc_mv);

    if (ret < 0)
    {
        return ret;
    }

    *voltage_mv = adc_mv * (R_TOP_KOHM + R_BOTTOM_KOHM) / R_BOTTOM_KOHM;

    return 0;
}
