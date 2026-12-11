#include "drive_controller.h"

#include <errno.h>
#include <stdbool.h>
#include <stdlib.h>

#include <zephyr/kernel.h>
#include <zephyr/sys/printk.h>

#include "motor_controller.h"

#define DRIVE_TIMEOUT_MS 500

K_MUTEX_DEFINE(drive_mutex);

static int64_t last_command_ms;
static bool drive_active;

static void drive_timeout_handler(struct k_work *work);

K_WORK_DELAYABLE_DEFINE(drive_timeout_work, drive_timeout_handler);

static void drive_timeout_handler(struct k_work *work)
{
    ARG_UNUSED(work);

    k_mutex_lock(&drive_mutex, K_FOREVER);

    if (drive_active)
    {
        int64_t elapsed = k_uptime_get() - last_command_ms;

        if (elapsed >= DRIVE_TIMEOUT_MS)
        {
            drive_active = false;

            int ret = motor_drive(0, 0);

            if (ret < 0)
            {
                printk("Failsafe motor stop failed: %d\n", ret);
            }
            else
            {
                printk("Drive timeout: motors stopped\n");
            }
        }
        else
        {
            int ret = k_work_reschedule(&drive_timeout_work, K_MSEC(DRIVE_TIMEOUT_MS - elapsed));

            if (ret < 0)
            {
                drive_active = false;
                (void)motor_drive(0, 0);
                printk("Failsafe scheduling failed: %d\n", ret);
            }
        }
    }

    k_mutex_unlock(&drive_mutex);
}

int drive_controller_apply(int throttle, int steering)
{
    if (throttle < -100 || throttle > 100 || steering < -100 || steering > 100)
    {
        return -EINVAL;
    }

    int left = throttle + steering;
    int right = throttle - steering;

    int max_speed = abs(left);

    if (abs(right) > max_speed)
    {
        max_speed = abs(right);
    }

    if (max_speed > 100)
    {
        left = left * 100 / max_speed;
        right = right * 100 / max_speed;
    }

    k_mutex_lock(&drive_mutex, K_FOREVER);

    int ret = motor_drive(left, right);
    if (ret < 0)
    {
        drive_active = false;
        (void)k_work_cancel_delayable(&drive_timeout_work);
        (void)motor_drive(0, 0);
    }
    else if (left == 0 && right == 0)
    {
        drive_active = false;
        (void)k_work_cancel_delayable(&drive_timeout_work);
    }
    else
    {
        last_command_ms = k_uptime_get();
        drive_active = true;

        int schedule_ret = k_work_reschedule(
            &drive_timeout_work,
            K_MSEC(DRIVE_TIMEOUT_MS));

        if (schedule_ret < 0)
        {
            drive_active = false;
            (void)motor_drive(0, 0);
            ret = schedule_ret;
        }
    }

    k_mutex_unlock(&drive_mutex);

    return ret;
}