package com.chemscanner.omniscient.marrow.services

import android.content.Context
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * MQTT Mesh Bridge for Sovereign Mesh & IoT telemetry over TLS (ssl://broker.emqx.io:8883).
 * Raw-packet MQTT VPN relaying has been intentionally removed for security;
 * Phantom Tunnel operates locally via RFC 8484 TLS 1.3 DNS-over-HTTPS in SovereignVpnService.
 */
@Singleton
class QuantumIotBridge @Inject constructor(
    @ApplicationContext private val context: Context,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val shadowMesh: ShadowMeshService,
    private val lifiService: Lazy<LiFiService>,
    private val geminiService: Lazy<GeminiService>
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mqttClient: MqttClient? = null
    private val clientId = "Marrow_Node_${UUID.randomUUID().toString().take(8)}"

    private val AI_RELAY_REQUEST = "sci_os/v6/akasha/ai_req"
    private val AI_RELAY_RESPONSE = "sci_os/v6/akasha/ai_res"
    private val SOVEREIGN_TOPIC = "sci_os/v6/phantom/delta"

    init {
        setupMqtt("ssl://broker.emqx.io:8883")
        startNodeWatchdog()
        monitorAndPublish()
    }

    @Suppress("UNUSED_PARAMETER")
    fun setVpnCallback(callback: (ByteArray) -> Unit) {
        // Legacy MQTT VPN callback disabled; SovereignVpnService handles DNS locally via DoH TLS 1.3.
    }

    private fun setupMqtt(url: String) {
        scope.launch {
            while (isActive) {
                try {
                    if (mqttClient?.isConnected == true) return@launch
                    runCatching { mqttClient?.disconnect() }
                    mqttClient = MqttClient(url, clientId, MemoryPersistence())
                    val options = MqttConnectOptions().apply {
                        isCleanSession = true
                        connectionTimeout = 8
                        keepAliveInterval = 60
                        isAutomaticReconnect = true
                    }
                    mqttClient?.setCallback(object : MqttCallbackExtended {
                        override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                            subscribeToAll()
                            globalKnowledge.logEvent("IOT_BRIDGE", "MQTT TLS Grid connected ($serverURI)", 5)
                        }
                        override fun connectionLost(cause: Throwable?) {
                            Timber.w(cause, "QuantumIotBridge MQTT connection lost")
                        }
                        override fun messageArrived(topic: String?, message: MqttMessage?) {
                            handleIncomingTraffic(topic, message?.payload?.let { String(it) } ?: "")
                        }
                        override fun deliveryComplete(token: IMqttDeliveryToken?) {}
                    })
                    mqttClient?.connect(options)
                    return@launch
                } catch (e: Exception) {
                    Timber.w(e, "QuantumIotBridge MQTT connect failed; retrying in 15s")
                    delay(15_000)
                }
            }
        }
    }

    private fun subscribeToAll() {
        try {
            val topics = arrayOf(SOVEREIGN_TOPIC, AI_RELAY_REQUEST, AI_RELAY_RESPONSE)
            mqttClient?.subscribe(topics, IntArray(topics.size) { 1 })
        } catch (e: Exception) {
            Timber.w(e, "QuantumIotBridge subscribe error")
        }
    }

    private fun handleIncomingTraffic(topic: String?, payload: String) {
        scope.launch(Dispatchers.IO) {
            when (topic) {
                SOVEREIGN_TOPIC -> shadowMesh.decryptAndHandle(payload)
                AI_RELAY_REQUEST -> handleAiRequest(payload)
                AI_RELAY_RESPONSE -> handleAiResponse(payload)
            }
        }
    }

    private suspend fun handleAiRequest(payload: String) {
        if (payload.startsWith("REQ|") && !payload.contains(clientId)) {
            val parts = payload.split("|")
            if (parts.size >= 3) {
                val senderId = parts[1]
                val prompt = parts[2]
                val result = geminiService.getOrNull()?.generateContent(prompt, "AKASHA_NODE", 0)
                if (!result.isNullOrBlank()) {
                    publishSignal(AI_RELAY_RESPONSE, "RES|$senderId|$result")
                }
            }
        }
    }

    private fun handleAiResponse(payload: String) {
        if (payload.startsWith("RES|$clientId|")) {
            val content = payload.substringAfter("RES|$clientId|")
            globalKnowledge.setRelayResponse(content)
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun tunnelVpnPacket(packet: ByteArray) {
        // Disabled intentionally: Phantom Tunnel now uses real local RFC 8484 TLS 1.3 DoH
        // inside SovereignVpnService rather than broadcasting raw packets over public MQTT.
        Timber.d("QuantumIotBridge: legacy MQTT VPN packet relay is disabled.")
    }

    fun tunnelAiRequest(prompt: String) {
        globalKnowledge.setRelayResponse(null)
        publishSignal(AI_RELAY_REQUEST, "REQ|$clientId|$prompt")
    }

    fun publishSignal(topic: String, payload: String) {
        try {
            if (mqttClient?.isConnected == true) {
                mqttClient?.publish(topic, MqttMessage(payload.toByteArray()).apply { qos = 0 })
            }
        } catch (e: Exception) {
            Timber.w(e, "QuantumIotBridge publish failed for topic=$topic")
        }
    }

    fun emitQuantumPulse(type: String) { publishSignal("sci_os/quantum/pulse", "TYPE:$type") }
    fun syncPhysicalEnvironment(state: String) { publishSignal("sci_os/environment/sync", "STATE:$state") }
    fun updateEnvironmentalSync(anomalyType: String) { publishSignal("sci_os/environment/anomaly", "ANOMALY:$anomalyType") }

    private fun startNodeWatchdog() {
        scope.launch {
            while (isActive) {
                val nodes = globalKnowledge.iotNodes.value
                nodes.forEach { (id, node) ->
                    if (node.status == "OFFLINE") publishSignal("sci_os/grid/reroute", "SOURCE:$id|TARGET:AUTONOMOUS_MESH")
                }
                delay(15_000)
            }
        }
    }

    private fun monitorAndPublish() {
        scope.launch {
            globalKnowledge.neuralLoad.collectLatest { load ->
                if (load > 0.85f) publishSignal("sci_os/lab/cooling", "MODE:EMERGENCY_VENT")
            }
        }
    }
}
