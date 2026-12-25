package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.NeoObject
import com.chemscanner.omniscient.marrow.utils.NetworkHelper
import com.chemscanner.omniscient.marrow.utils.XilonProfManager
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Real NASA NeoWS Near-Earth Object feed monitor.
 * Populates full asteroid distance (km & AU), diameter, velocity, and hazard flags from api.nasa.gov.
 */
@Singleton
class PlanetaryDefenseService @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val neuralLattice: XilonNeuralLatticeService,
    private val ttsService: TextToSpeechService,
    private val haptics: HapticFeedbackService,
    private val xilonProf: XilonProfManager,
    private val networkHelper: NetworkHelper,
    private val gson: Gson,
    private val keyVault: SovereignKeyVault
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient()
    private var defenseJob: Job? = null

    fun updateServiceStatus(active: Boolean) {
        if (active) {
            scope.launch(Dispatchers.Main) {
                ttsService.speak("Scutul planetar NASA NeoWS este activ. Se citesc datele reale ale asteroizilor.")
            }
            startMonitoring()
        } else {
            stopMonitoring()
        }
    }

    private fun startMonitoring() {
        defenseJob?.cancel()
        defenseJob = scope.launch {
            while (isActive) {
                try {
                    fetchRealNasaData()
                } catch (e: Exception) {
                    Timber.e(e, "Planetary Shield Disturbance")
                }
                delay(1_800_000) // 30 min
            }
        }
    }

    private fun stopMonitoring() {
        defenseJob?.cancel()
        defenseJob = null
    }

    private suspend fun fetchRealNasaData() = withContext(Dispatchers.IO) {
        if (!networkHelper.isNetworkConnected()) return@withContext

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val today = sdf.format(Date())
        val apiKey = keyVault.getKey("NASA").ifBlank { "DEMO_KEY" }

        val url = "https://api.nasa.gov/neo/rest/v1/feed?start_date=$today&end_date=$today&api_key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "OmniSovereignLab/2.1")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: return@withContext
                    val json = gson.fromJson(body, JsonObject::class.java)
                    val nearEarthObjectsJson = json.getAsJsonObject("near_earth_objects")?.getAsJsonArray(today)

                    if (nearEarthObjectsJson != null) {
                        val fullNeoList = mutableListOf<NeoObject>()
                        nearEarthObjectsJson.forEach { element ->
                            val neo = element.asJsonObject
                            val closeData = neo.getAsJsonArray("close_approach_data")
                            if (closeData != null && closeData.size() > 0) {
                                val approach = closeData.get(0).asJsonObject
                                val distKm = approach.getAsJsonObject("miss_distance")
                                    ?.get("kilometers")?.asString?.toDoubleOrNull() ?: 0.0
                                val velKms = approach.getAsJsonObject("relative_velocity")
                                    ?.get("kilometers_per_second")?.asString?.toDoubleOrNull() ?: 0.0
                                val diaMax = neo.getAsJsonObject("estimated_diameter")
                                    ?.getAsJsonObject("meters")
                                    ?.get("estimated_diameter_max")?.asDouble ?: 0.0
                                val hazardous = neo.get("is_potentially_hazardous_asteroid")?.asBoolean ?: false

                                fullNeoList.add(
                                    NeoObject(
                                        id = neo.get("id")?.asString ?: "",
                                        name = neo.get("name")?.asString ?: "Unknown NEO",
                                        distanceAu = distKm / 149_597_870.7,
                                        missDistanceKm = distKm,
                                        velocityKms = velKms,
                                        velocityKmh = velKms * 3600.0,
                                        diameterMeters = diaMax,
                                        diameterM = diaMax.toFloat(),
                                        isHazardous = hazardous,
                                        isPotentiallyHazardous = hazardous,
                                        closeApproachDate = today,
                                        timestamp = System.currentTimeMillis()
                                    )
                                )
                            }
                        }

                        val sortedList = fullNeoList.sortedBy { it.missDistanceKm }
                        globalKnowledge.updateNeos(sortedList)
                        sortedList.firstOrNull { it.isHazardous }?.let { auditSovereignThreat(it) }
                    }
                } else {
                    Timber.w("NASA NeoWS returned HTTP ${response.code}")
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "NASA NeoWS Sync Fault")
        }
    }

    private suspend fun auditSovereignThreat(neo: NeoObject) {
        if (!neo.isHazardous) return

        val prompt = """
            [AUDIT_APARARE_PLANETARA]
            ASTEROID: ${neo.name}
            DISTANTA_TRECERE: ${"%.0f".format(neo.missDistanceKm)} km
            DIAMETRU_MAX: ${"%.0f".format(neo.diameterMeters)} m
            VITEZA_RELATIVA: ${"%.2f".format(neo.velocityKms)} km/s

            Evaluează obiectiv datele NASA NeoWS de mai sus în română, concis.
        """.trimIndent()

        try {
            val report = neuralLattice.computeSovereignIntelligence(prompt)
            globalKnowledge.logEvent("PLANETARY_DEFENSE", "Audit NeoWS: $report", 5)

            withContext(Dispatchers.Main) {
                haptics.heavyImpact()
                ttsService.speak(report)
            }
            xilonProf.recordDiscovery("THREAT_AUDIT_NEOWS", report, 5)
        } catch (e: Exception) {
            Timber.w(e, "Planetary defense AI audit skipped")
        }
    }
}
