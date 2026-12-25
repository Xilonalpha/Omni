package com.chemscanner.omniscient.ui.viewmodels

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.RealSignalGateway
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject
import kotlin.math.log10

data class SpectralWave(
    val id: Int,
    val type: String,
    val frequency: Float,
    val intensity: Float,
    val color: Long,
    val label: String = ""
)

data class SpectralUiState(
    val waves: List<SpectralWave> = emptyList(),
    val isScanning: Boolean = false,
    val activeSensors: Int = 0,
    val emfMicroTesla: Float = 0f,
    val lightLux: Float = 0f,
    val vibrationG: Float = 0f,
    val pressureHpa: Float? = null,
    val hasMagnetometer: Boolean = false,
    val hasLightSensor: Boolean = false,
    val hasAccelerometer: Boolean = false,
    val hasBarometer: Boolean = false,
    val networkTransport: String = "OFFLINE",
    val networkBandwidthMbps: Int = 0,
    val networkPingMs: Int? = null,
    val detectedAnomalies: Int = 0,
    val anomalyStatus: String = "NORMAL",
    val anomalyReport: String? = null,
    val errorMessage: String? = null,
    val isAnalyzing: Boolean = false
)

/**
 * SPECTRAL EYE v27.0 (REAL HARDWARE SENSOR TELEMETRY + CROSS-SENSOR AI AUDIT).
 * Reads genuine Android hardware sensors (Magnetometer uT, Accelerometer g, Light lux, Barometer hPa)
 * and real ConnectivityManager link capabilities + TCP RTT. Zero fabricated RF spectrum numbers.
 */
@HiltViewModel
class SpectralEyeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val realSignalGateway: RealSignalGateway,
    private val ttsService: TextToSpeechService,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val geminiService: GeminiService,
    private val notary: BlockchainNotaryService
) : ViewModel() {

    private val _uiState = MutableStateFlow(SpectralUiState())
    val uiState: StateFlow<SpectralUiState> = _uiState.asStateFlow()

    init {
        detectHardwareSensors()
        realSignalGateway.startMonitoring()
        startSensorStream()
        startNetworkProbeLoop()
    }

    private fun detectHardwareSensors() {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val hasMag = sm?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null
        val hasAccel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
        val hasLight = sm?.getDefaultSensor(Sensor.TYPE_LIGHT) != null
        val hasBaro = sm?.getDefaultSensor(Sensor.TYPE_PRESSURE) != null
        val count = listOf(hasMag, hasAccel, hasLight, hasBaro).count { it }

        _uiState.update {
            it.copy(
                activeSensors = count,
                hasMagnetometer = hasMag,
                hasAccelerometer = hasAccel,
                hasLightSensor = hasLight,
                hasBarometer = hasBaro,
                isScanning = count > 0
            )
        }
    }

    private fun startSensorStream() {
        viewModelScope.launch {
            globalKnowledge.realSignals.collectLatest { signals ->
                val state = _uiState.value
                val emf = signals.emfIntensity
                val vibration = signals.seismicIntensity
                val lux = signals.ambientLuminosity
                val baro = if (state.hasBarometer) signals.barometricPressure else null

                // Real physical threshold: Earth's geomagnetic field is ~25-65 uT;
                // >85 uT indicates a strong nearby ferromagnetic or electromagnetic source.
                val emfAnomaly = state.hasMagnetometer && emf > 85f
                val vibrationAnomaly = state.hasAccelerometer && vibration > 0.35f
                val anomalyCount = (if (emfAnomaly) 1 else 0) + (if (vibrationAnomaly) 1 else 0)
                val statusText = when {
                    emfAnomaly && vibrationAnomaly -> "EMF RIDICAT + VIBRAȚII"
                    emfAnomaly -> "SURSĂ MAGNETICĂ PUTERNICĂ (>85 µT)"
                    vibrationAnomaly -> "VIBRAȚIE / ȘOC MECANIC"
                    state.activeSensors == 0 -> "FĂRĂ SENZORI HARDWARE"
                    else -> "NOMINAL"
                }

                _uiState.update {
                    it.copy(
                        emfMicroTesla = emf,
                        vibrationG = vibration,
                        lightLux = lux,
                        pressureHpa = baro,
                        detectedAnomalies = anomalyCount,
                        anomalyStatus = statusText
                    )
                }

                if (state.hasMagnetometer) {
                    refreshWaveList(
                        SpectralWave(
                            id = 0,
                            type = "MAGNETIC",
                            frequency = (0.6f + (emf / 60f)).coerceIn(0.4f, 3.0f),
                            intensity = (emf / 100f).coerceIn(0.15f, 1.3f),
                            color = 0xFF00E5FF,
                            label = "EMF: ${"%.1f".format(emf)} µT"
                        )
                    )
                }

                if (state.hasAccelerometer) {
                    refreshWaveList(
                        SpectralWave(
                            id = 1,
                            type = "SEISMIC",
                            frequency = (0.8f + vibration * 4f).coerceIn(0.5f, 4.0f),
                            intensity = (0.15f + vibration * 1.5f).coerceIn(0.15f, 1.3f),
                            color = 0xFF7C4DFF,
                            label = "ACCEL: ${"%.3f".format(vibration)} g"
                        )
                    )
                }

                if (state.hasLightSensor) {
                    val normalizedLux = if (lux > 0f) (log10(lux + 1f) / 4f).coerceIn(0.15f, 1.2f) else 0.15f
                    refreshWaveList(
                        SpectralWave(
                            id = 2,
                            type = "OPTICAL",
                            frequency = 1.0f + normalizedLux,
                            intensity = normalizedLux,
                            color = 0xFFFFD54F,
                            label = "LUX: ${"%.0f".format(lux)} lx"
                        )
                    )
                }
            }
        }
    }

    private fun startNetworkProbeLoop() {
        viewModelScope.launch {
            while (isActive) {
                val (transport, downMbps, rttMs) = probeRealNetwork()
                _uiState.update {
                    it.copy(
                        networkTransport = transport,
                        networkBandwidthMbps = downMbps,
                        networkPingMs = rttMs
                    )
                }
                val pingIntensity = when {
                    rttMs == null -> 0.12f
                    rttMs < 60 -> 0.9f
                    rttMs < 150 -> 0.6f
                    else -> 0.35f
                }
                refreshWaveList(
                    SpectralWave(
                        id = 3,
                        type = "NET_LINK",
                        frequency = if (rttMs != null) (2.2f - (rttMs / 200f)).coerceIn(0.4f, 2.2f) else 0.3f,
                        intensity = pingIntensity,
                        color = 0xFF00E676,
                        label = if (rttMs != null) "$transport • ${rttMs}ms" else transport
                    )
                )
                delay(10_000)
            }
        }
    }

    private suspend fun probeRealNetwork(): Triple<String, Int, Int?> = withContext(Dispatchers.IO) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = if (activeNetwork != null) cm.getNetworkCapabilities(activeNetwork) else null

        val transport = when {
            caps == null -> "OFFLINE"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WI-FI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELULAR"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "ACTIV"
        }

        val downMbps = if (caps != null) caps.linkDownstreamBandwidthKbps / 1000 else 0

        val rttMs = if (caps != null) {
            try {
                val start = System.nanoTime()
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("1.1.1.1", 443), 1500)
                }
                ((System.nanoTime() - start) / 1_000_000L).toInt()
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

        Triple(transport, downMbps, rttMs)
    }

    fun performCrossSensorAudit() {
        if (_uiState.value.isAnalyzing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzing = true, errorMessage = null) }

            val s = _uiState.value
            val prompt = """
                [AUDIT SENZORI HARDWARE DISPOZITIV]
                - Magnetometru (câmp magnetic total): ${if (s.hasMagnetometer) "${"%.2f".format(s.emfMicroTesla)} µT (câmp geomagnetic natural ~25-65 µT)" else "Indisponibil"}
                - Accelerometru (vibrație față de 1g): ${if (s.hasAccelerometer) "${"%.4f".format(s.vibrationG)} g" else "Indisponibil"}
                - Senzor lumină ambientală: ${if (s.hasLightSensor) "${"%.1f".format(s.lightLux)} lux" else "Indisponibil"}
                - Barometru: ${s.pressureHpa?.let { "${"%.1f".format(it)} hPa" } ?: "Indisponibil"}
                - Rețea activă: ${s.networkTransport}, lățime bandă estimată ${s.networkBandwidthMbps} Mbps, RTT TCP: ${s.networkPingMs?.let { "${it} ms" } ?: "indisponibil"}
                - Alerte fizice detectate: ${s.anomalyStatus}

                Ești ANA. Interpretează strict tehnic și realist aceste măsurători reale ale senzorilor telefonului, în limba română (4-6 propoziții clare). Nu inventa semnale cosmice sau frecvențe radio nemăsurate.
            """.trimIndent()

            try {
                val analysis = geminiService.generateContent(prompt, "ANA - SIGNAL ANALYST")
                if (analysis.isBlank() || analysis.startsWith("Eroare", ignoreCase = true)) {
                    _uiState.update {
                        it.copy(
                            isAnalyzing = false,
                            errorMessage = analysis.ifBlank { "Serviciul AI nu este disponibil." }
                        )
                    }
                    return@launch
                }

                _uiState.update { it.copy(isAnalyzing = false, anomalyReport = analysis.trim()) }
                notary.notarizeDiscovery(
                    "SPECTRAL_AUDIT",
                    "EMF=${"%.1f".format(s.emfMicroTesla)}uT, Lux=${"%.0f".format(s.lightLux)}, Net=${s.networkTransport}"
                )
                ttsService.speak("Auditul senzorilor a fost finalizat.")
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        errorMessage = "Eroare audit AI: ${e.message ?: "Verificați conexiunea."}"
                    )
                }
            }
        }
    }

    private fun refreshWaveList(newWave: SpectralWave) {
        _uiState.update { state ->
            val currentWaves = state.waves.toMutableList()
            val index = currentWaves.indexOfFirst { it.id == newWave.id }
            if (index != -1) currentWaves[index] = newWave else currentWaves.add(newWave)
            state.copy(waves = currentWaves.sortedBy { it.id })
        }
    }
}
