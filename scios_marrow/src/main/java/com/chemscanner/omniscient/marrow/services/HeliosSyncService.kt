package com.chemscanner.omniscient.marrow.services

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.chemscanner.omniscient.marrow.data.dao.BlockchainDao
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Ambient-light gated relay listener.
 * Safely guards FirebaseDatabase initialization so missing Realtime Database configuration never crashes the app.
 */
@Singleton
class HeliosSyncService @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService,
    private val blockchainNotary: BlockchainNotaryService,
    private val blockchainDao: BlockchainDao,
    private val shadowMesh: Lazy<ShadowMeshService>
) : SensorEventListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var sensorManager: SensorManager? = null
    private var lightSensor: Sensor? = null
    private var isHeliosActive = false

    private var lastLux = 0f
    private var isEnvironmentActive = false

    private val heliosFlux: DatabaseReference? = runCatching {
        FirebaseDatabase.getInstance().getReference("marrow_helios_flux")
    }.onFailure {
        Timber.w(it, "HeliosSync: Firebase Realtime Database not configured; Helios cloud relay disabled.")
    }.getOrNull()

    init {
        sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
        attachGalacticListener()
    }

    fun initiateHeliosLink(active: Boolean) {
        isHeliosActive = active
        if (active) {
            if (heliosFlux == null) {
                globalKnowledge.logEvent("HELIOS", "Firebase Realtime Database indisponibil; modul Helios nu este configurat.", 3)
                isHeliosActive = false
                return
            }
            sensorManager?.registerListener(this, lightSensor, SensorManager.SENSOR_DELAY_NORMAL)
            globalKnowledge.logEvent("HELIOS", "Helios Light-Gated Link Active.", 4)
        } else {
            sensorManager?.unregisterListener(this)
            globalKnowledge.logEvent("HELIOS", "Helios Link Standby.", 2)
        }
    }

    private fun attachGalacticListener() {
        val ref = heliosFlux ?: return
        ref.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!isHeliosActive || !snapshot.exists()) return
                snapshot.children.forEach { child ->
                    val data = child.child("payload").value as? String ?: return@forEach
                    val packetKey = child.key ?: return@forEach
                    if (isEnvironmentActive) {
                        processIncomingGalacticPacket(data, packetKey)
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Timber.w("Helios: RTDB sync cancelled (${error.message})")
            }
        })
    }

    private fun processIncomingGalacticPacket(encryptedData: String, packetKey: String) {
        scope.launch {
            val history = globalKnowledge.events.value
            if (history.none { it.description.contains(encryptedData.take(15)) }) {
                withContext(Dispatchers.Main) {
                    globalKnowledge.logEvent("HELIOS", "Packet received via Helios relay.", 4)
                }
                shadowMesh.getOrNull()?.decryptAndHandle(encryptedData)
                heliosFlux?.child(packetKey)?.removeValue()
            }
        }
    }

    fun injectSignalIntoFlux(payload: String) {
        val ref = heliosFlux ?: return
        scope.launch {
            try {
                val packetId = ref.push().key ?: return@launch
                val packetData = mapOf(
                    "payload" to payload,
                    "timestamp" to System.currentTimeMillis()
                )
                ref.child(packetId).setValue(packetData).addOnSuccessListener {
                    globalKnowledge.logEvent("HELIOS", "Signal transmitted via Helios relay.", 4)
                }
                blockchainNotary.notarizeDiscovery("HELIOS_RELAY", payload)
            } catch (e: Exception) {
                Timber.e(e, "Helios Injection Fault")
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!isHeliosActive || event == null) return
        if (event.sensor.type == Sensor.TYPE_LIGHT) {
            val currentLux = event.values[0]
            val delta = abs(currentLux - lastLux)
            isEnvironmentActive = currentLux > 10f || delta > 5f
            lastLux = currentLux
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
