#include "ultrasonic_sensor.h"

#include <errno.h>

#include <zephyr/device.h>
#include <zephyr/devicetree.h>
#include <zephyr/drivers/sensor.h>

#define ULTRASONIC_NODE DT_NODELABEL(ultrasonic_sensor)

static const struct device *const ultrasonic_dev = DEVICE_DT_GET(ULTRASONIC_NODE);

int ultrasonic_sensor_init(void)
{
    if (!device_is_ready(ultrasonic_dev))
        return -ENODEV;

    return 0;
}

int ultrasonic_sensor_read_mm(int32_t *distance_mm)
{
    if (distance_mm == NULL)
        return -EINVAL;

    int ret = sensor_sample_fetch(ultrasonic_dev);
    if (ret < 0)
        return ret;

    struct sensor_value distance;

    ret = sensor_channel_get(
        ultrasonic_dev,
        SENSOR_CHAN_DISTANCE,
        &distance);

    if (ret < 0)
        return ret;

    *distance_mm = (int32_t)sensor_value_to_milli(&distance);

    return 0;
}
