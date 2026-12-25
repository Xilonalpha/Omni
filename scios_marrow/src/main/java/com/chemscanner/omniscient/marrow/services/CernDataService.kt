package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.utils.XilonProfManager
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern
import javax.inject.Inject
import javax.inject.Singleton

data class CernOpenDataRecord(
    val id: String,
    val title: String,
    val experiment: String,
    val collisionEnergy: String,
    val datePublished: String,
    val doi: String
)

data class CernLiveTelemetry(
    val statusText: String = "Standby (Link CERN oprit)",
    val beamEnergyTev: Double = 0.0,
    val isStableBeams: Boolean = false,
    val isVistarsReachable: Boolean = false,
    val openDataCount: Int = 0,
    val openDataRecords: List<CernOpenDataRecord> = emptyList(),
    val lastSyncEpochMs: Long = 0L
)

/**
 * CERN DATA SERVICE v5.0 (REAL CERN OPEN DATA PORTAL API + LIVE VISTARS PROBE).
 * - Deduplicated monitorJob + real stopMonitoring().
 * - Never fabricates hardcoded 13.6 TeV when CERN Vistars is offline or in technical stop.
 * - Fetches real published LHC experiment datasets from https://opendata.cern.ch/api/records/.
 */
@Singleton
class CernDataService @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService,
    private val xilonProf: XilonProfManager,
    private val resourceAcquisition: ResourceAcquisitionService,
    private val blockchainNotary: BlockchainNotaryService,
    private val neuralLattice: XilonNeuralLatticeService
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    private val cernVistarsUrl = "https://op-webtools.web.cern.ch/vistar/vistars.php?usr=LHC1"
    private val cernOpenDataUrl = "https://opendata.cern.ch/api/records/?page=1&size=6&sort=mostrecent"

    private val _liveTelemetry = MutableStateFlow(CernLiveTelemetry())
    val liveTelemetry: StateFlow<CernLiveTelemetry> = _liveTelemetry.asStateFlow()

    private var monitorJob: Job? = null

    fun startMonitoring() {
        if (monitorJob?.isActive == true) return
        monitorJob = scope.launch {
            globalKnowledge.logEvent("CERN_LHC", "Pornire sincronizare CERN Open Data & Vistars...", 3)
            while (isActive) {
                try {
                    refreshTelemetryOnce()
                } catch (e: Exception) {
                    Timber.e(e, "CERN telemetry refresh failed")
                }
                delay(180_000)
            }
        }
    }

    fun stopMonitoring() {
        monitorJob?.cancel()
        monitorJob = null
        _liveTelemetry.value = _liveTelemetry.value.copy(
            statusText = "Monitorizare CERN oprită",
            isStableBeams = false
        )
        globalKnowledge.logEvent("CERN_LHC", "Link monitorizare CERN oprit.", 2)
    }

    suspend fun refreshTelemetryOnce() = withContext(Dispatchers.IO) {
        val (vistarsOk, beamMode, energyTev, stable) = fetchVistarsProbe()
        val (totalRecords, records) = fetchCernOpenDataRecords()

        val statusSummary = when {
            vistarsOk && energyTev > 0.0 -> "CERN Vistars LIVE • $beamMode (${"%.2f".format(energyTev)} TeV)"
            vistarsOk -> "CERN Vistars LIVE • $beamMode (fără fascicul activ)"
            records.isNotEmpty() -> "CERN Open Data LIVE ($totalRecords seturi publice) • Vistars indisponibil"
            else -> "OFFLINE — CERN Vistars și Open Data nu răspund"
        }

        _liveTelemetry.value = CernLiveTelemetry(
            statusText = statusSummary,
            beamEnergyTev = energyTev,
            isStableBeams = stable,
            isVistarsReachable = vistarsOk,
            openDataCount = totalRecords,
            openDataRecords = records,
            lastSyncEpochMs = System.currentTimeMillis()
        )

        globalKnowledge.logEvent(
            "CERN_LHC",
            if (records.isNotEmpty()) {
                "CERN Sync: $statusSummary | Ultim dataset: ${records.first().experiment} — ${records.first().title.take(70)}"
            } else {
                "CERN Sync: $statusSummary"
            },
            if (stable || records.isNotEmpty()) 3 else 2
        )
    }

    private data class VistarsResult(
        val reachable: Boolean,
        val mode: String,
        val energyTev: Double,
        val stableBeams: Boolean
    )

    private fun fetchVistarsProbe(): VistarsResult {
        return try {
            val request = Request.Builder()
                .url(cernVistarsUrl)
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return VistarsResult(false, "HTTP ${response.code}", 0.0, false)
                }
                val html = response.body?.string() ?: ""
                val stable = html.contains("STABLE BEAMS", ignoreCase = true)
                val energyMatcher = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:TeV|GeV)", Pattern.CASE_INSENSITIVE).matcher(html)
                var parsedEnergyTev = 0.0
                if (energyMatcher.find()) {
                    val value = energyMatcher.group(1)?.toDoubleOrNull() ?: 0.0
                    parsedEnergyTev = if (energyMatcher.group(0).contains("GeV", ignoreCase = true)) {
                        value / 1000.0
                    } else {
                        value
                    }
                }
                val mode = when {
                    stable -> "STABLE BEAMS"
                    html.contains("NO BEAM", ignoreCase = true) -> "NO BEAM"
                    html.contains("INJECTION", ignoreCase = true) -> "INJECTION"
                    html.contains("RAMP", ignoreCase = true) -> "RAMP"
                    html.contains("SHUTDOWN", ignoreCase = true) || html.contains("TECHNICAL STOP", ignoreCase = true) -> "TECHNICAL STOP"
                    else -> "STANDBY / PAGE ONLINE"
                }
                VistarsResult(true, mode, parsedEnergyTev, stable)
            }
        } catch (e: Exception) {
            Timber.w("CERN Vistars probe unavailable: ${e.message}")
            VistarsResult(false, "OFFLINE", 0.0, false)
        }
    }

    private fun fetchCernOpenDataRecords(): Pair<Int, List<CernOpenDataRecord>> {
        return try {
            val request = Request.Builder()
                .url(cernOpenDataUrl)
                .header("User-Agent", "OmniSovereignLab/2.1")
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return 0 to emptyList()
                val body = response.body?.string() ?: return 0 to emptyList()
                val root = JsonParser.parseString(body).asJsonObject
                val hitsObj = root.getAsJsonObject("hits") ?: return 0 to emptyList()
                val total = hitsObj.get("total")?.asInt ?: 0
                val hitsArray = hitsObj.getAsJsonArray("hits") ?: return total to emptyList()

                val list = mutableListOf<CernOpenDataRecord>()
                for (el in hitsArray) {
                    val item = el.asJsonObject
                    val meta = item.getAsJsonObject("metadata") ?: continue
                    val id = item.get("id")?.asString ?: continue
                    val title = meta.get("title")?.asString ?: "CERN Record #$id"
                    val expArr = meta.getAsJsonArray("experiment")
                    val experiment = if (expArr != null && expArr.size() > 0) expArr[0].asString else "CERN"
                    val collision = meta.getAsJsonObject("collision_information")
                    val energy = collision?.get("energy")?.asString ?: "N/A"
                    val date = meta.get("date_published")?.asString ?: ""
                    val doi = meta.get("doi")?.asString ?: ""

                    list.add(
                        CernOpenDataRecord(
                            id = id,
                            title = title,
                            experiment = experiment,
                            collisionEnergy = energy,
                            datePublished = date,
                            doi = doi
                        )
                    )
                }
                total to list
            }
        } catch (e: Exception) {
            Timber.w("CERN Open Data API unavailable: ${e.message}")
            0 to emptyList()
        }
    }

    /**
     * Runs a grounded AI analysis on the real live CERN telemetry & latest Open Data datasets.
     */
    suspend fun analyzeCollisionData(): String = withContext(Dispatchers.IO) {
        if (_liveTelemetry.value.lastSyncEpochMs == 0L) {
            refreshTelemetryOnce()
        }
        val t = _liveTelemetry.value
        val latestList = t.openDataRecords.take(3).joinToString("\n") {
            "- [${it.experiment}] ${it.title} (Energie: ${it.collisionEnergy}, An: ${it.datePublished}, DOI: ${it.doi.ifBlank { "N/A" }})"
        }.ifBlank { "Niciun set CERN Open Data încărcat momentan (offline)." }

        val prompt = """
            [ANALIZĂ DATE REALE CERN]
            Status Vistars: ${t.statusText}
            Energie fascicul raportată: ${if (t.beamEnergyTev > 0) "${"%.2f".format(t.beamEnergyTev)} TeV" else "Indisponibilă / 0 TeV"}
            Total seturi publice CERN Open Data: ${t.openDataCount}
            Cele mai recente dataset-uri publicate pe opendata.cern.ch:
            $latestList

            Oferă un rezumat științific clar în limba română (4-6 propoziții) despre aceste experimente și seturi de date reale ale CERN. Nu inventa particule noi sau anomalii inexistente.
        """.trimIndent()

        val result = neuralLattice.computeSovereignIntelligence(prompt)
        if (result.isNotBlank()) {
            blockchainNotary.notarizeDiscovery("CERN_OPEN_DATA_AUDIT", "Records=${t.openDataCount} | Status=${t.statusText}")
            xilonProf.recordDiscovery("CERN_ANALYSIS", result.take(180), 4)
        }
        return@withContext result
    }
}
