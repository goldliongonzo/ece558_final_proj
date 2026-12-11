#include "wifi_manager.h"

#include <errno.h>
#include <stdbool.h>
#include <string.h>

#include <zephyr/kernel.h>
#include <zephyr/sys/printk.h>
#include <zephyr/net/net_if.h>
#include <zephyr/net/net_mgmt.h>
#include <zephyr/net/net_event.h>
#include <zephyr/net/wifi_mgmt.h>

static struct net_mgmt_event_callback wifi_cb;
static struct net_mgmt_event_callback ipv4_cb;
static bool callback_registered;

K_SEM_DEFINE(wifi_ready_sem, 0, 1);

static void wifi_event_handler(struct net_mgmt_event_callback *cb, uint64_t event, struct net_if *iface)
{
    ARG_UNUSED(iface);

    switch (event)
    {
    case NET_EVENT_WIFI_CONNECT_RESULT:
    {
        const struct wifi_status *status = cb->info;

        if (status != NULL && status->status == 0)
        {
            printk("Wi-Fi connected\n");
        }
        else
        {
            printk("Wi-Fi connection failed\n");
        }
        break;
    }

    case NET_EVENT_WIFI_DISCONNECT_RESULT:
        printk("Wi-Fi disconnected\n");
        break;

    case NET_EVENT_IPV4_DHCP_BOUND:
        k_sem_give(&wifi_ready_sem);
        printk("Wi-Fi IP address assigned\n");
        break;

    default:
        break;
    }
}

int wifi_connect(const char *ssid, const char *password)
{
    if (ssid == NULL || password == NULL)
    {
        return -EINVAL;
    }

    size_t ssid_length = strlen(ssid);
    size_t password_length = strlen(password);

    if (ssid_length == 0 || ssid_length > 32 ||
        password_length < 8 || password_length > 63)
    {
        return -EINVAL;
    }

    struct net_if *iface = net_if_get_wifi_sta();

    if (iface == NULL)
    {
        return -ENODEV;
    }

    if (!callback_registered)
    {
        net_mgmt_init_event_callback(
            &wifi_cb,
            wifi_event_handler,
            NET_EVENT_WIFI_CONNECT_RESULT |
                NET_EVENT_WIFI_DISCONNECT_RESULT);

        net_mgmt_add_event_callback(&wifi_cb);

        net_mgmt_init_event_callback(
            &ipv4_cb,
            wifi_event_handler,
            NET_EVENT_IPV4_DHCP_BOUND);

        net_mgmt_add_event_callback(&ipv4_cb);

        callback_registered = true;
    }

    struct wifi_connect_req_params params = {
        .ssid = (const uint8_t *)ssid,
        .ssid_length = ssid_length,
        .psk = (const uint8_t *)password,
        .psk_length = password_length,
        .security = WIFI_SECURITY_TYPE_PSK,
        .channel = WIFI_CHANNEL_ANY,
        .band = WIFI_FREQ_BAND_2_4_GHZ,
    };

    printk("Connecting to Wi-Fi: %s\n", ssid);

    k_sem_reset(&wifi_ready_sem);

    return net_mgmt(
        NET_REQUEST_WIFI_CONNECT,
        iface,
        &params,
        sizeof(params));
}

int wifi_manager_wait_for_ip(void)
{
    return k_sem_take(&wifi_ready_sem, K_SECONDS(15));
}
