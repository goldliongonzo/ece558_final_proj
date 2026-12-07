package com.example.rccarcontroller

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallback
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

sealed class MqttConnectionState {
    data object Disconnected : MqttConnectionState()
    data class Connecting(val serverUri: String) : MqttConnectionState()
    data class Connected(val serverUri: String) : MqttConnectionState()
    data class Error(val message: String) : MqttConnectionState()
}

object MqttManager {
    private const val TAG = "MqttManager"

    private var mqttClient: MqttAsyncClient? = null
    private var currentConfig: MqttConfig = MqttConfig()

    private val _connectionState = MutableStateFlow<MqttConnectionState>(MqttConnectionState.Disconnected)
    val connectionState: StateFlow<MqttConnectionState> = _connectionState.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.IO)

    fun initialize(context: Context) {
        currentConfig = MqttConfig.loadFromAssets(context)
    }

    fun connect(config: MqttConfig = currentConfig) {
        currentConfig = config
        val serverUri = config.tcpServerUri

        if (_connectionState.value is MqttConnectionState.Connected ||
            _connectionState.value is MqttConnectionState.Connecting
        ) {
            Log.d(TAG, "MQTT client is already connecting or connected to $serverUri")
            return
        }

        scope.launch {
            try {
                _connectionState.value = MqttConnectionState.Connecting(serverUri)
                Log.i(TAG, "Connecting to EMQX MQTT Broker over TCP: $serverUri")

                mqttClient?.disconnect()
                mqttClient?.close()

                val client = MqttAsyncClient(serverUri, config.clientId, MemoryPersistence())
                mqttClient = client

                val options = MqttConnectOptions().apply {
                    isCleanSession = config.cleanSession
                    keepAliveInterval = config.keepAliveSec
                    connectionTimeout = config.connectionTimeoutSec
                    if (config.username.isNotBlank()) {
                        userName = config.username
                    }
                    if (config.password.isNotBlank()) {
                        password = config.password.toCharArray()
                    }
                }

                client.setCallback(object : MqttCallback {
                    override fun connectionLost(cause: Throwable?) {
                        Log.w(TAG, "MQTT Connection lost: ${cause?.localizedMessage}")
                        _connectionState.value = MqttConnectionState.Error("Connection lost: ${cause?.localizedMessage}")
                    }

                    override fun messageArrived(topic: String?, message: MqttMessage?) {
                        val payload = message?.payload?.let { String(it) } ?: ""
                        Log.d(TAG, "MQTT Message arrived on topic [$topic]: $payload")
                    }

                    override fun deliveryComplete(token: IMqttDeliveryToken?) {}
                })

                client.connect(options, null, object : IMqttActionListener {
                    override fun onSuccess(asyncActionToken: IMqttToken?) {
                        Log.i(TAG, "Successfully connected to EMQX server at $serverUri")
                        _connectionState.value = MqttConnectionState.Connected(serverUri)
                    }

                    override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                        val errorMsg = exception?.localizedMessage ?: "Failed to connect to EMQX server"
                        Log.e(TAG, "MQTT Connection failed: $errorMsg", exception)
                        _connectionState.value = MqttConnectionState.Error(errorMsg)
                    }
                })

            } catch (e: Exception) {
                val errorMsg = e.localizedMessage ?: "MQTT Initialization Error"
                Log.e(TAG, errorMsg, e)
                _connectionState.value = MqttConnectionState.Error(errorMsg)
            }
        }
    }

    fun disconnect() {
        scope.launch {
            try {
                mqttClient?.disconnect()
                mqttClient?.close()
                mqttClient = null
                _connectionState.value = MqttConnectionState.Disconnected
                Log.i(TAG, "Disconnected from MQTT broker")
            } catch (e: Exception) {
                Log.e(TAG, "Error disconnecting MQTT client", e)
                _connectionState.value = MqttConnectionState.Disconnected
            }
        }
    }

    /**
     * Publishes joystick state JSON payload to the configured EMQX control topic.
     * Payload format: {"throttle": Y-value * 100, "steering": X-value * 100}
     */
    fun publishJoystickState(steeringX: Float, throttleY: Float) {
        val client = mqttClient ?: return
        if (!client.isConnected) return

        scope.launch {
            try {
                val throttleVal = (throttleY * 100f).roundToInt()
                val steeringVal = (steeringX * 100f).roundToInt()

                val payloadJson = JSONObject().apply {
                    put("throttle", throttleVal)
                    put("steering", steeringVal)
                }

                val message = MqttMessage(payloadJson.toString().toByteArray()).apply {
                    this.qos = currentConfig.qos
                    this.isRetained = currentConfig.retain
                }

                client.publish(currentConfig.controlTopic, message)
                Log.d(TAG, "Published joystick payload to [${currentConfig.controlTopic}]: $payloadJson")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to publish joystick state to ${currentConfig.controlTopic}", e)
            }
        }
    }

    fun publishControl(steeringX: Float, throttleY: Float) {
        publishJoystickState(steeringX, throttleY)
    }

    fun publishSteering(steeringX: Float) {
        publishJoystickState(steeringX = steeringX, throttleY = 0f)
    }

    fun publishThrottle(throttleY: Float) {
        publishJoystickState(steeringX = 0f, throttleY = throttleY)
    }
}
