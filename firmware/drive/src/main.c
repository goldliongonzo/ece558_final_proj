#include <zephyr/kernel.h>
#include <zephyr/sys/printk.h>

#include "motor_controller.h"
#include "drive_controller.h"
#include "wifi_manager.h"
#include "wifi_credentials.h"
#include "mqtt_service.h"
#include "ultrasonic_sensor.h"
#include "battery_monitor.h"

int main(void)
{
    int ret = motor_controller_init();

    if (ret < 0)
    {
        printk("Motor initialization failed: %d\n", ret);
        return 0;
    }

    printk("Motor controller initialized\n");

    ret = ultrasonic_sensor_init();

    if (ret < 0)
    {
        printk("Ultrasonic sensor initialization failed: %d\n", ret);
        return 0;
    }

    printk("Ultrasonic sensor initialized!\n");

    ret = battery_monitor_init();

    if (ret < 0)
    {
        printk("Battery monitor initialization failed: %d\n", ret);
        return 0;
    }

    printk("Battery monitor initialized!\n");

    ret = wifi_connect(WIFI_SSID, WIFI_PASSWORD);

    if (ret < 0)
    {
        printk("Wi-Fi request failed: %d\n", ret);
        return 0;
    }

    ret = wifi_manager_wait_for_ip();

    if (ret < 0)
    {
        printk("Wi-Fi IP assignment timed out\n");
        return 0;
    }

    ret = mqtt_service_connect("c21faeda.ala.dedicated.aws.emqxcloud.com", 1883);

    if (ret < 0)
    {
        printk("MQTT connection failed: %d\n", ret);
        return 0;
    }

    int64_t last_sensor_ms = 0;
    int64_t last_battery_ms = 0;

    while (1)
    {
        if (k_uptime_get() - last_sensor_ms >= 250)
        {
            last_sensor_ms = k_uptime_get();

            int32_t distance_mm;

            int ret = ultrasonic_sensor_read_mm(&distance_mm);

            if (ret == 0)
            {
                printk("Distance: %d mm\n", (int)distance_mm);
            }
            else
            {
                printk("Ultrasonic read failed: %d\n", ret);
            }
        }

        if (k_uptime_get() - last_battery_ms >= 250)
        {
            last_battery_ms = k_uptime_get();

            int32_t voltage_mv;

            int ret = battery_monitor_read_mv(&voltage_mv);

            if (ret == 0)
            {
                ret = motor_set_battery_voltage(voltage_mv);
                printk("Battery: %d.%02d V\n", (int)(voltage_mv / 1000), (int)((voltage_mv % 1000) / 10));
            }
            else
            {
                printk("Battery read failed: %d\n", ret);
            }
        }

        ret = mqtt_service_process();

        if (ret < 0)
        {
            printk("MQTT processing stopped: %d\n", ret);
            (void)motor_drive(0, 0);
            break;
        }
    }
}
