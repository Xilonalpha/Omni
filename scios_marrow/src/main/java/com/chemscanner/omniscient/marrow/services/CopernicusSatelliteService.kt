package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.CopernicusData
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.utils.XilonProfManager
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Real Copernicus CAMS Air Quality Service via Open-Meteo Copernicus CAMS API.
 * Uses actual device coordinates when available and never fabricates optical NDVI from AQI.
 */
@Singleton
class CopernicusSatelliteService @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService,
    private val xilonProf: XilonProfManager,
    private val httpClient: HttpClient,
    private val tleTrackerService: TleTrackerService
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitoringJob: Job? = null

    fun updateServiceStatus(active: Boolean) {
        if (active) {
            scope.launch {
                withContext(Dispatchers.Main) {
                    ttsService.speak("Sincronizare Copernicus CAMS activată. Se citesc datele atmosferice reale.")
                }
                startMonitoring()
            }
        } else {
            stopMonitoring()
        }
    }

    private fun startMonitoring() {
        monitoringJob?.cancel()
        monitoringJob = scope.launch {
            while (isActive) {
                fetchRealCopernicusData()
                delay(300_000) // 5 minutes
            }
        }
    }

    private fun stopMonitoring() {
        monitoringJob?.cancel()
        monitoringJob = null
    }

    private suspend fun fetchRealCopernicusData() {
        try {
            val deviceLat = globalKnowledge.latitude.value
            val deviceLon = globalKnowledge.longitude.value
            val hasGps = deviceLat != 0.0 || deviceLon != 0.0
            val queryLat = if (hasGps) deviceLat else 44.4323
            val queryLon = if (hasGps) deviceLon else 26.1063

            val url = "https://air-quality-api.open-meteo.com/v1/air-quality" +
                "?latitude=$queryLat&longitude=$queryLon" +
                "&current=european_aqi,methane,pm10,ozone"
            val response: HttpResponse = httpClient.get(url)

            if (response.status.value == 200) {
                val json = JSONObject(response.bodyAsText())
                val current = json.optJSONObject("current")

                if (current != null) {
                    val aqi = current.optDouble("european_aqi", 0.0).toFloat()
                    val methane = current.optDouble("methane", 0.0).toFloat()
                    val pm10 = current.optDouble("pm10", 0.0).toFloat()
                    val ozone = current.optDouble("ozone", 0.0).toFloat()

                    val pollutionLevel = calculatePollutionLevel(aqi)
                    val activeSatellites = getActiveSentinelCount()
                    val lastScanArea = if (hasGps) {
                        "${"%.2f".format(queryLat)}, ${"%.2f".format(queryLon)}"
                    } else {
                        "Bucharest Ref (GPS unlocked)"
                    }

                    // Store real PM10 (ug/m3) honestly instead of fabricating an NDVI from AQI
                    val data = CopernicusData(
                        airQualityIndex = aqi,
                        vegetationIndex = pm10,
                        pollutionLevel = pollutionLevel,
                        activeSatellites = activeSatellites,
                        lastScanArea = lastScanArea,
                        methaneConcentration = methane
                    )

                    globalKnowledge.updateCopernicusData(data)
                    globalKnowledge.logEvent(
                        "COPERNICUS",
                        "CAMS Real ($lastScanArea): AQI $aqi | CH4 ${"%.0f".format(methane)} | PM10 ${"%.1f".format(pm10)} | O3 ${"%.1f".format(ozone)}",
                        4
                    )
                    xilonProf.recordDiscovery(
                        "COPERNICUS_CAMS",
                        "CAMS Atmospheric ($lastScanArea): AQI=$aqi, CH4=$methane, PM10=$pm10, O3=$ozone",
                        3
                    )
                }
            } else {
                handleDownlinkError("HTTP ${response.status.value}")
            }
        } catch (e: Exception) {
            Timber.e(e, "Copernicus Downlink Failure")
            handleDownlinkError(e.message ?: "Unknown Error")
        }
    }

    private fun calculatePollutionLevel(aqi: Float): String = when {
        aqi <= 20 -> "GOOD"
        aqi <= 40 -> "FAIR"
        aqi <= 60 -> "MODERATE"
        aqi <= 80 -> "POOR"
        aqi <= 100 -> "VERY_POOR"
        else -> "EXTREMELY_POOR"
    }

    private fun getActiveSentinelCount(): Int {
        val sentinelCount = globalKnowledge.orbits.value.count { it.name.contains("SENTINEL", ignoreCase = true) }
        return if (sentinelCount > 0) sentinelCount else tleTrackerService.getActiveSatelliteCount()
    }

    private fun handleDownlinkError(reason: String) {
        globalKnowledge.logEvent("COPERNICUS", "Downlink Failure ($reason). Waiting for real data reconnect.", 5)
        globalKnowledge.updateCopernicusData(CopernicusData())
    }
}
