package com.example.rccarcontroller

import android.content.Context
import org.json.JSONObject

data class CameraConfig(
    val ipAddress: String = "192.168.4.1",
    val port: Int = 81,
    val streamEndpoint: String = "/stream",
    val statusEndpoint: String = "/status",
    val controlEndpoint: String = "/control",
    val resolution: String = "VGA",
    val targetFps: Int = 25,
    val quality: Int = 10,
    val maxRetryCount: Int = 3,
    val connectionTimeoutMs: Int = 5000
) {
    /**
     * Constructs the full HTTP URL for the MJPEG stream.
     * E.g., "http://192.168.4.1:81/stream"
     */
    val streamUrl: String
        get() {
            val formattedEndpoint = if (streamEndpoint.startsWith("/")) streamEndpoint else "/$streamEndpoint"
            return "http://$ipAddress:$port$formattedEndpoint"
        }

    /**
     * Constructs the base HTTP URL for the camera web server.
     * E.g., "http://192.168.4.1:81"
     */
    val baseUrl: String
        get() = "http://$ipAddress:$port"

    fun toJsonString(): String {
        val json = JSONObject()
        json.put("ipAddress", ipAddress)
        json.put("port", port)
        json.put("streamEndpoint", streamEndpoint)
        json.put("statusEndpoint", statusEndpoint)
        json.put("controlEndpoint", controlEndpoint)
        json.put("resolution", resolution)
        json.put("targetFps", targetFps)
        json.put("quality", quality)
        json.put("maxRetryCount", maxRetryCount)
        json.put("connectionTimeoutMs", connectionTimeoutMs)
        return json.toString(2)
    }

    companion object {
        private const val ASSET_FILE_NAME = "camera_config.json"

        fun fromJsonString(jsonString: String): CameraConfig {
            val json = JSONObject(jsonString)
            return CameraConfig(
                ipAddress = json.optString("ipAddress", "192.168.4.1"),
                port = json.optInt("port", 81),
                streamEndpoint = json.optString("streamEndpoint", "/stream"),
                statusEndpoint = json.optString("statusEndpoint", "/status"),
                controlEndpoint = json.optString("controlEndpoint", "/control"),
                resolution = json.optString("resolution", "VGA"),
                targetFps = json.optInt("targetFps", 25),
                quality = json.optInt("quality", 10),
                maxRetryCount = json.optInt("maxRetryCount", 3),
                connectionTimeoutMs = json.optInt("connectionTimeoutMs", 5000)
            )
        }

        fun loadFromAssets(context: Context): CameraConfig {
            return try {
                val jsonString = context.assets.open(ASSET_FILE_NAME).bufferedReader().use { it.readText() }
                fromJsonString(jsonString)
            } catch (e: Exception) {
                e.printStackTrace()
                CameraConfig()
            }
        }
    }
}
