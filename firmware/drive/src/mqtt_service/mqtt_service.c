#include "mqtt_service.h"
#include "mqtt_credentials.h"

#include <errno.h>
#include <stdbool.h>
#include <stdint.h>
#include <string.h>

#include <zephyr/kernel.h>
#include <zephyr/sys/printk.h>
#include <zephyr/net/mqtt.h>
#include <zephyr/net/socket.h>
#include <zephyr/posix/poll.h>
#include <zephyr/posix/arpa/inet.h>
#include <zephyr/posix/netdb.h>

#include <zephyr/data/json.h>
#include <zephyr/sys/util.h>

#include "drive_controller.h"

#define MQTT_CLIENT_ID "ece558-rc-car"
#define MQTT_CONTROL_TOPIC "rccar/control"

#define MQTT_BUFFER_SIZE 512
#define MQTT_CONNECT_TIMEOUT_MS 5000
#define MQTT_POLL_INTERVAL_MS 100
#define MQTT_SUBSCRIBE_MESSAGE_ID 1

static struct mqtt_client client;
static struct sockaddr_in broker;

static uint8_t rx_buffer[MQTT_BUFFER_SIZE];
static uint8_t tx_buffer[MQTT_BUFFER_SIZE];

static struct mqtt_utf8 mqtt_username = {
    .utf8 = (const uint8_t *)MQTT_USERNAME,
    .size = sizeof(MQTT_USERNAME) - 1,
};

static struct mqtt_utf8 mqtt_password = {
    .utf8 = (const uint8_t *)MQTT_PASSWORD,
    .size = sizeof(MQTT_PASSWORD) - 1,
};

static bool connected;
static bool connack_received;
static bool suback_received;
static bool subscribed;

struct drive_command
{
    int throttle;
    int steering;
};

static const struct json_obj_descr drive_command_descr[] = {
    JSON_OBJ_DESCR_PRIM(struct drive_command, throttle, JSON_TOK_NUMBER),
    JSON_OBJ_DESCR_PRIM(struct drive_command, steering, JSON_TOK_NUMBER),
};

static void stop_motors(void)
{
    int ret = drive_controller_apply(0, 0);

    if (ret < 0)
    {
        printk("Failed to stop motors: %d\n", ret);
    }
}

static void handle_drive_message(struct mqtt_client *const client,
                                 const struct mqtt_evt *evt)
{
    uint32_t length = evt->param.publish.message.payload.len;
    uint8_t payload[128];
    int ret;

    if (length >= sizeof(payload))
    {
        uint8_t discard[64];
        uint32_t remaining = length;

        while (remaining > 0)
        {
            size_t chunk = MIN(remaining, sizeof(discard));

            ret = mqtt_readall_publish_payload(
                client, discard, chunk);

            if (ret < 0)
            {
                printk("MQTT payload discard failed: %d\n", ret);
                return;
            }

            remaining -= chunk;
        }

        printk("MQTT payload too large\n");
        goto acknowledge;
    }

    ret = mqtt_readall_publish_payload(client, payload, length);

    if (ret < 0)
    {
        printk("MQTT payload read failed: %d\n", ret);
        return;
    }

    payload[length] = '\0';

    if (evt->param.publish.retain_flag)
    {
        printk("Ignoring retained drive command\n");
        goto acknowledge;
    }

    struct drive_command command = {0};

    int64_t parsed = json_obj_parse(
        (char *)payload,
        length,
        drive_command_descr,
        ARRAY_SIZE(drive_command_descr),
        &command);

    if (parsed < 0 || (parsed & 0x3) != 0x3)
    {
        printk("Invalid drive JSON\n");
        goto acknowledge;
    }

    if (command.throttle < -100 || command.throttle > 100 ||
        command.steering < -100 || command.steering > 100)
    {
        printk("Drive command out of range\n");
        goto acknowledge;
    }

    printk("Throttle: %d, Steering: %d\n",
           command.throttle, command.steering);

    ret = drive_controller_apply(
        command.throttle, command.steering);

    if (ret < 0)
    {
        printk("Drive command failed: %d\n", ret);
        stop_motors();
    }

acknowledge:
    // QoS 1 requires a PUBACK even when the payload is rejected.
    if (evt->param.publish.message.topic.qos ==
        MQTT_QOS_1_AT_LEAST_ONCE)
    {
        struct mqtt_puback_param ack = {
            .message_id = evt->param.publish.message_id,
        };

        ret = mqtt_publish_qos1_ack(client, &ack);

        if (ret < 0)
        {
            printk("MQTT PUBACK failed: %d\n", ret);
        }
    }
}

static void mqtt_event_handler(struct mqtt_client *const client,
                               const struct mqtt_evt *evt)
{
    switch (evt->type)
    {
    case MQTT_EVT_CONNACK:
        connack_received = true;

        if (evt->result == 0)
        {
            connected = true;
            printk("MQTT connected to broker!\n");
        }
        else
        {
            connected = false;
            printk("MQTT connection rejected: %d\n",
                   evt->result);
        }
        break;

    case MQTT_EVT_DISCONNECT:
        connected = false;
        subscribed = false;

        printk("MQTT disconnected: %d\n", evt->result);
        stop_motors();
        break;

    case MQTT_EVT_SUBACK:
        if (evt->param.suback.message_id !=
            MQTT_SUBSCRIBE_MESSAGE_ID)
        {
            break;
        }

        suback_received = true;

        if (evt->result == 0 &&
            evt->param.suback.return_codes.len > 0 &&
            evt->param.suback.return_codes.data[0] ==
                MQTT_SUBACK_SUCCESS_QoS_1)
        {
            subscribed = true;
            printk("MQTT subscribed successfully: %s (QoS 1)\n",
                   MQTT_CONTROL_TOPIC);
        }
        else
        {
            subscribed = false;
            printk("MQTT subscription failed\n");
        }
        break;

    case MQTT_EVT_PUBLISH:
        handle_drive_message(client, evt);
        break;

    default:
        break;
    }
}

static int mqtt_poll(int timeout_ms)
{
    struct pollfd fd = {
        .fd = client.transport.tcp.sock,
        .events = POLLIN,
    };

    int ret = poll(&fd, 1, timeout_ms);

    if (ret < 0)
    {
        return -errno;
    }

    if (ret == 0)
    {
        return 0;
    }

    if (fd.revents & (POLLERR | POLLHUP | POLLNVAL))
    {
        return -ENOTCONN;
    }

    if (fd.revents & POLLIN)
    {
        return mqtt_input(&client);
    }

    return 0;
}

static int resolve_broker(const char *hostname, uint16_t port)
{
    struct addrinfo hints = {
        .ai_family = AF_INET,
        .ai_socktype = SOCK_STREAM,
    };

    struct addrinfo *result = NULL;

    int ret = getaddrinfo(hostname, NULL, &hints, &result);

    if (ret != 0 || result == NULL)
    {
        printk("MQTT DNS lookup failed: %d\n", ret);

        if (result != NULL)
        {
            freeaddrinfo(result);
        }

        return -EHOSTUNREACH;
    }

    if (result->ai_addrlen < sizeof(broker))
    {
        freeaddrinfo(result);
        return -EINVAL;
    }

    memcpy(&broker, result->ai_addr, sizeof(broker));
    broker.sin_port = htons(port);

    freeaddrinfo(result);

    return 0;
}

int mqtt_service_connect(const char *broker_host, uint16_t port)
{
    if (broker_host == NULL)
    {
        return -EINVAL;
    }

    connected = false;
    connack_received = false;
    suback_received = false;
    subscribed = false;

    memset(&broker, 0, sizeof(broker));

    int ret = resolve_broker(broker_host, port);

    if (ret < 0)
    {
        stop_motors();
        return ret;
    }

    mqtt_client_init(&client);

    client.clean_session = 1;

    client.broker = &broker;
    client.evt_cb = mqtt_event_handler;

    client.client_id.utf8 =
        (const uint8_t *)MQTT_CLIENT_ID;
    client.client_id.size =
        sizeof(MQTT_CLIENT_ID) - 1;

    client.user_name = &mqtt_username;
    client.password = &mqtt_password;

    client.protocol_version = MQTT_VERSION_3_1_1;
    client.transport.type = MQTT_TRANSPORT_NON_SECURE;

    client.rx_buf = rx_buffer;
    client.rx_buf_size = sizeof(rx_buffer);

    client.tx_buf = tx_buffer;
    client.tx_buf_size = sizeof(tx_buffer);

    client.keepalive = 60;

    printk("Connecting to MQTT broker %s:%u\n",
           broker_host, port);

    ret = mqtt_connect(&client);

    if (ret < 0)
    {
        stop_motors();
        return ret;
    }

    int64_t deadline =
        k_uptime_get() + MQTT_CONNECT_TIMEOUT_MS;

    while (!connack_received && k_uptime_get() < deadline)
    {
        int timeout = (int)(deadline - k_uptime_get());

        ret = mqtt_poll(timeout);

        if (ret < 0)
        {
            break;
        }
    }

    if (ret < 0 || !connected)
    {
        (void)mqtt_abort(&client);
        connected = false;
        stop_motors();

        if (ret < 0)
        {
            return ret;
        }

        return connack_received ? -ECONNREFUSED : -ETIMEDOUT;
    }

    ret = mqtt_service_subscribe(MQTT_CONTROL_TOPIC);

    if (ret < 0)
    {
        printk("MQTT subscribe request failed: %d\n", ret);

        (void)mqtt_abort(&client);
        connected = false;
        stop_motors();

        return ret;
    }

    printk("MQTT subscription requested: %s\n",
           MQTT_CONTROL_TOPIC);

    deadline = k_uptime_get() + MQTT_CONNECT_TIMEOUT_MS;

    while (!suback_received && connected &&
           k_uptime_get() < deadline)
    {
        int timeout = (int)(deadline - k_uptime_get());

        ret = mqtt_poll(timeout);

        if (ret < 0)
        {
            break;
        }
    }

    if (ret < 0 || !connected || !subscribed)
    {
        (void)mqtt_abort(&client);
        connected = false;
        subscribed = false;
        stop_motors();

        if (ret < 0)
        {
            return ret;
        }

        return suback_received ? -EACCES : -ETIMEDOUT;
    }

    return 0;
}

int mqtt_service_process(void)
{
    if (!connected || !subscribed)
    {
        stop_motors();
        return -ENOTCONN;
    }

    int ret = mqtt_poll(MQTT_POLL_INTERVAL_MS);

    if (ret < 0)
    {
        (void)mqtt_abort(&client);
        connected = false;
        subscribed = false;
        stop_motors();

        return ret;
    }

    if (!connected)
    {
        stop_motors();
        return -ENOTCONN;
    }

    ret = mqtt_live(&client);

    if (ret < 0 && ret != -EAGAIN)
    {
        (void)mqtt_abort(&client);
        connected = false;
        subscribed = false;
        stop_motors();

        return ret;
    }

    return 0;
}

int mqtt_service_subscribe(const char *topic)
{
    if (topic == NULL)
    {
        return -EINVAL;
    }

    if (!connected)
    {
        return -ENOTCONN;
    }

    struct mqtt_topic mqtt_topic = {
        .topic = {
            .utf8 = (const uint8_t *)topic,
            .size = strlen(topic),
        },
        .qos = MQTT_QOS_1_AT_LEAST_ONCE,
    };

    struct mqtt_subscription_list subscription = {
        .list = &mqtt_topic,
        .list_count = 1,
        .message_id = MQTT_SUBSCRIBE_MESSAGE_ID,
    };

    return mqtt_subscribe(&client, &subscription);
}
