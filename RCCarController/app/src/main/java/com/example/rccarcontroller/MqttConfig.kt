package com.example.rccarcontroller

import android.content.Context
import org.json.JSONObject

data class MqttConfig(
    val brokerUrl: String = "c21faeda.ala.dedicated.aws.emqxcloud.com",
    val port: Int = 1883,
    val username: String = "",
    val password: String = "",
    val controlTopic: String = "rccar/control",
    val qos: Int = 1,
    val retain: Boolean = false,
    val connectionTimeoutSec: Int = 15,
    val keepAliveSec: Int = 60,
    val cleanSession: Boolean = true,
    val publishIntervalMs: Long = 100L,
    val originRepeatCount: Int = 3,
    val clientId: String = "RCCarController_Android"
) {
    /**
     * Full TCP Server URI format required by MQTT Paho client (e.g. "tcp://c21faeda.ala.dedicated.aws.emqxcloud.com:1883")
     */
    val tcpServerUri: String
        get() {
            val formattedHost = when {
                brokerUrl.startsWith("tcp://") || brokerUrl.startsWith("ssl://") -> brokerUrl
                else -> "tcp://$brokerUrl"
            }
            return if (formattedHost.substringAfterLast(":", "").toIntOrNull() != null) {
                formattedHost
            } else {
                "$formattedHost:$port"
            }
        }

    fun toJsonString(): String {
        val json = JSONObject()
        json.put("broker_url", brokerUrl)
        json.put("port", port)
        json.put("username", username)
        json.put("password", password)
        json.put("control_topic", controlTopic)
        json.put("qos", qos)
        json.put("retain", retain)
        json.put("connection_timeout_sec", connectionTimeoutSec)
        json.put("keep_alive_sec", keepAliveSec)
        json.put("clean_session", cleanSession)
        json.put("publish_interval_ms", publishIntervalMs)
        json.put("origin_repeat_count", originRepeatCount)
        return json.toString(2)
    }

    companion object {
        private const val ASSET_FILE_NAME = "config.json"
        private const val PREFS_NAME = "rccar_mqtt_prefs"

        fun fromJsonString(jsonString: String): MqttConfig {
            val json = JSONObject(jsonString)
            return MqttConfig(
                brokerUrl = json.optString("broker_url", "c21faeda.ala.dedicated.aws.emqxcloud.com"),
                port = json.optInt("port", 1883),
                username = json.optString("username", ""),
                password = json.optString("password", ""),
                controlTopic = json.optString("control_topic", "rccar/control"),
                qos = json.optInt("qos", 1),
                retain = json.optBoolean("retain", false),
                connectionTimeoutSec = json.optInt("connection_timeout_sec", 15),
                keepAliveSec = json.optInt("keep_alive_sec", 60),
                cleanSession = json.optBoolean("clean_session", true),
                publishIntervalMs = json.optLong("publish_interval_ms", 100L),
                originRepeatCount = json.optInt("origin_repeat_count", 3)
            )
        }

        fun loadFromAssets(context: Context): MqttConfig {
            return try {
                val jsonString = context.assets.open(ASSET_FILE_NAME).bufferedReader().use { it.readText() }
                fromJsonString(jsonString)
            } catch (e: Exception) {
                e.printStackTrace()
                MqttConfig()
            }
        }

        fun load(context: Context): MqttConfig {
            val baseConfig = loadFromAssets(context)
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

            return baseConfig.copy(
                brokerUrl = prefs.getString("broker_url", baseConfig.brokerUrl) ?: baseConfig.brokerUrl,
                username = prefs.getString("username", baseConfig.username) ?: baseConfig.username,
                password = prefs.getString("password", baseConfig.password) ?: baseConfig.password,
                controlTopic = prefs.getString("control_topic", baseConfig.controlTopic) ?: baseConfig.controlTopic
            )
        }

        fun saveToPrefs(context: Context, config: MqttConfig) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString("broker_url", config.brokerUrl)
                .putString("username", config.username)
                .putString("password", config.password)
                .putString("control_topic", config.controlTopic)
                .apply()
        }

        fun resetToDefaults(context: Context): MqttConfig {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().clear().apply()
            return loadFromAssets(context)
        }
    }
}
