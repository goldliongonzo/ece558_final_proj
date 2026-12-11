#include <Arduino.h>
#include <WiFi.h>
#include "esp_camera.h"
#include "img_converters.h"
#include "esp_http_server.h"

const char *ssid = "YOUR_SSID";
const char *password = "YOUR_PASSWORD";

// Freenove ESP32-S3-WROOM CAM pinout (CAMERA_MODEL_ESP32S3_EYE)
#define PWDN_GPIO_NUM -1
#define RESET_GPIO_NUM -1
#define XCLK_GPIO_NUM 15
#define SIOD_GPIO_NUM 4
#define SIOC_GPIO_NUM 5
#define Y9_GPIO_NUM 16
#define Y8_GPIO_NUM 17
#define Y7_GPIO_NUM 18
#define Y6_GPIO_NUM 12
#define Y5_GPIO_NUM 10
#define Y4_GPIO_NUM 8
#define Y3_GPIO_NUM 9
#define Y2_GPIO_NUM 11
#define VSYNC_GPIO_NUM 6
#define HREF_GPIO_NUM 7
#define PCLK_GPIO_NUM 13

bool useHardwareJpeg = true;

static esp_err_t streamHandler(httpd_req_t *req)
{
    camera_fb_t *fb = NULL;
    esp_err_t res = httpd_resp_set_type(req, "multipart/x-mixed-replace;boundary=frame");
    if (res != ESP_OK)
        return res;

    char partHeader[64];
    unsigned long lastReport = millis();
    uint32_t framesSent = 0;
    while (true)
    {
        fb = esp_camera_fb_get();
        if (!fb)
            continue;

        uint8_t *jpgBuf = fb->buf;
        size_t jpgLen = fb->len;
        bool converted = false;

        if (!useHardwareJpeg)
        {
            // Quality 45 keeps software JPEG encoding as fast as possible on raw sensors
            converted = frame2jpg(fb, 45, &jpgBuf, &jpgLen);
            if (!converted)
            {
                esp_camera_fb_return(fb);
                if (res == ESP_OK)
                {
                    framesSent++;

                    unsigned long now = millis();
                    if (now - lastReport >= 2000)
                    {
                        float fps = framesSent * 1000.0f / (now - lastReport);
                        Serial.printf("Stream FPS: %.1f\n", fps);

                        framesSent = 0;
                        lastReport = now;
                    }
                }
                continue;
            }
        }

        size_t hlen = snprintf(partHeader, sizeof(partHeader),
                               "--frame\r\nContent-Type: image/jpeg\r\nContent-Length: %u\r\n\r\n",
                               (uint32_t)jpgLen);
        res = httpd_resp_send_chunk(req, partHeader, hlen);
        if (res == ESP_OK)
            res = httpd_resp_send_chunk(req, (const char *)jpgBuf, jpgLen);
        if (res == ESP_OK)
            res = httpd_resp_send_chunk(req, "\r\n", 2);

        if (converted)
            free(jpgBuf);
        esp_camera_fb_return(fb);
        if (res != ESP_OK)
            break;
    }
    return res;
}

void startStreamServer()
{
    httpd_config_t config = HTTPD_DEFAULT_CONFIG();
    httpd_handle_t server = NULL;
    httpd_uri_t streamUri = {.uri = "/", .method = HTTP_GET, .handler = streamHandler, .user_ctx = NULL};
    if (httpd_start(&server, &config) == ESP_OK)
    {
        httpd_register_uri_handler(server, &streamUri);
    }
}

void setup()
{
    Serial.begin(115200);
    delay(1500);

    camera_config_t config = {};
    config.ledc_channel = LEDC_CHANNEL_0;
    config.ledc_timer = LEDC_TIMER_0;
    config.pin_d0 = Y2_GPIO_NUM;
    config.pin_d1 = Y3_GPIO_NUM;
    config.pin_d2 = Y4_GPIO_NUM;
    config.pin_d3 = Y5_GPIO_NUM;
    config.pin_d4 = Y6_GPIO_NUM;
    config.pin_d5 = Y7_GPIO_NUM;
    config.pin_d6 = Y8_GPIO_NUM;
    config.pin_d7 = Y9_GPIO_NUM;
    config.pin_xclk = XCLK_GPIO_NUM;
    config.pin_pclk = PCLK_GPIO_NUM;
    config.pin_vsync = VSYNC_GPIO_NUM;
    config.pin_href = HREF_GPIO_NUM;
    config.pin_sccb_sda = SIOD_GPIO_NUM;
    config.pin_sccb_scl = SIOC_GPIO_NUM;
    config.pin_pwdn = PWDN_GPIO_NUM;
    config.pin_reset = RESET_GPIO_NUM;
    config.xclk_freq_hz = 22000000;
    config.frame_size = FRAMESIZE_SVGA; // 400x296
    config.pixel_format = PIXFORMAT_JPEG;
    config.grab_mode = CAMERA_GRAB_LATEST;
    config.fb_location = CAMERA_FB_IN_PSRAM;
    config.jpeg_quality = 12;
    config.fb_count = 2;

    esp_err_t err = esp_camera_init(&config);
    if (err == ESP_ERR_NOT_SUPPORTED)
    {
        useHardwareJpeg = false;
        config.pixel_format = PIXFORMAT_RGB565;
        err = esp_camera_init(&config);
    }
    if (err != ESP_OK)
    {
        Serial.printf("Camera init failed: 0x%x\n", err);
        return;
    }

    sensor_t *s = esp_camera_sensor_get();

    s->set_vflip(s, 1);
    s->set_hmirror(s, 1);

    camera_sensor_info_t *info = esp_camera_sensor_get_info(&s->id);

    Serial.println("\n=== Camera Module Report ===");
    Serial.printf("Chip Name     : %s\n", info ? info->name : "Unknown");
    Serial.printf("Sensor PID    : 0x%04X (VER 0x%02X, SCCB 0x%02X)\n", s->id.PID, s->id.VER, s->slv_addr);
    Serial.printf("Hardware JPEG : %s\n", (info && info->support_jpeg) ? "YES (Fast)" : "NO (Slow CPU fallback)");

    // Run a 30-frame capture + encode speed test at VGA (640x480)
    unsigned long startMs = millis();
    for (int i = 0; i < 30; i++)
    {
        camera_fb_t *fb = esp_camera_fb_get();
        if (fb)
        {
            if (!useHardwareJpeg)
            {
                uint8_t *tmp = NULL;
                size_t len = 0;
                if (frame2jpg(fb, 45, &tmp, &len))
                    free(tmp);
            }
            esp_camera_fb_return(fb);
        }
    }
    float fps = 30000.0f / (millis() - startMs);
    Serial.printf("VGA 640x480   : %.1f FPS\n", fps);
    Serial.println("============================");

    WiFi.begin(ssid, password);
    WiFi.setSleep(false);
    while (WiFi.status() != WL_CONNECTED)
        delay(300);

    startStreamServer();
    Serial.print("Live VGA Stream: http://");
    Serial.println(WiFi.localIP());
}

void loop()
{
    delay(1000);
}
