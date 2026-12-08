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
            val formattedEndpoint = when {
                streamEndpoint.isBlank() -> ""
                streamEndpoint.startsWith("/") -> streamEndpoint
                else -> "/$streamEndpoint"
            }
            return if (port == 80 || port == 0) {
                "http://$ipAddress$formattedEndpoint"
            } else {
                "http://$ipAddress:$port$formattedEndpoint"
            }
        }

    /**
     * Constructs the base HTTP URL for the camera web server.
     * E.g., "http://192.168.4.1:81"
     */
    val baseUrl: String
        get() = if (port == 80 || port == 0) "http://$ipAddress" else "http://$ipAddress:$port"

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
        private const val PREFS_NAME = "rccar_camera_prefs"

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

        fun load(context: Context): CameraConfig {
            val baseConfig = loadFromAssets(context)
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

            return baseConfig.copy(
                ipAddress = prefs.getString("ipAddress", baseConfig.ipAddress) ?: baseConfig.ipAddress,
                port = prefs.getInt("port", baseConfig.port),
                streamEndpoint = prefs.getString("streamEndpoint", baseConfig.streamEndpoint) ?: baseConfig.streamEndpoint
            )
        }

        fun saveToPrefs(context: Context, config: CameraConfig) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString("ipAddress", config.ipAddress)
                .putInt("port", config.port)
                .putString("streamEndpoint", config.streamEndpoint)
                .apply()
        }

        fun resetToDefaults(context: Context): CameraConfig {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().clear().apply()
            return loadFromAssets(context)
        }
    }
}
