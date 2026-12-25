package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.utils.XilonProfManager
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.pow

data class AtmosphericSignature(
    val oxygenLevel: Float,
    val methaneLevel: Float,
    val co2Level: Float,
    val bioIndex: Float,
    val isAnomaly: Boolean,
    val source: String = "NASA_TAP_ESI",
    val lensApertureKm: Double = 0.0
)

data class RawExoCandidate(
    val name: String,
    val hostStar: String,
    val ra: Double,
    val dec: Double,
    val period: Double,
    val radius: Double,
    val temp: Double,
    val distanceLy: Double,
    val disposition: String,
    val telescope: String,
    val signature: AtmosphericSignature? = null,
    val isSovereignDiscovery: Boolean = false,
    val arbitrationVerdict: String? = null
)

/**
 * SOVEREIGN EXOPLANET DISCOVERY ENGINE v23.0 (MULTI-CANDIDATE NASA TAP ROTATION).
 * AUTHORITY: ARCHITECT XILON.
 * - Fetches real batches of confirmed exoplanets from NASA Caltech Exoplanet Archive TAP.
 * - Tracks already-scanned worlds and rotates across distinct NASA sectors so every scan
 *   returns a different real candidate instead of repeating row #1 (e.g. Kepler-1711 b).
 * - Computes real Earth Similarity / Habitability Index from NASA pl_rade & pl_eqt.
 */
@Singleton
class SovereignExoDiscoveryService @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val geminiService: GeminiService,
    private val ttsService: TextToSpeechService,
    private val xilonProf: XilonProfManager,
    private val blockchainNotary: BlockchainNotaryService,
    private val client: OkHttpClient,
    private val swarmArbitrator: OmniscientSwarmArbitrator,
    private val omniAiService: OmniAiService
) {
    private val gson = Gson()
    private val baseTapUrl = "https://exoplanetarchive.ipac.caltech.edu/TAP/sync"
    private val poolMutex = Mutex()
    private val candidatePool = ArrayDeque<RawExoCandidate>()
    private val seenNames = LinkedHashSet<String>()
    private var sectorIndex = 0

    private val tapSectorQueries = listOf(
        // Sector 0: Latest 2024-2026 confirmed discoveries (TESS, JWST, Kepler, etc.)
        "select top 60 pl_name,hostname,ra,dec,pl_orbper,pl_rade,pl_eqt,sy_dist,disc_year,disc_facility from pscomppars where pl_rade is not null and pl_eqt is not null and sy_dist is not null and disc_year>=2023 order by disc_year desc, sy_dist asc",
        // Sector 1: Temperate / potentially habitable-zone candidates (180K - 350K)
        "select top 60 pl_name,hostname,ra,dec,pl_orbper,pl_rade,pl_eqt,sy_dist,disc_year,disc_facility from pscomppars where pl_rade is not null and pl_eqt between 180 and 350 and sy_dist is not null order by sy_dist asc",
        // Sector 2: Nearby exoplanets within ~50 parsecs (~163 light-years)
        "select top 60 pl_name,hostname,ra,dec,pl_orbper,pl_rade,pl_eqt,sy_dist,disc_year,disc_facility from pscomppars where pl_rade is not null and pl_eqt is not null and sy_dist between 1 and 50 order by sy_dist asc",
        // Sector 3: Super-Earths and terrestrial worlds (0.5 - 2.2 Earth radii)
        "select top 60 pl_name,hostname,ra,dec,pl_orbper,pl_rade,pl_eqt,sy_dist,disc_year,disc_facility from pscomppars where pl_rade between 0.5 and 2.2 and pl_eqt is not null and sy_dist is not null order by disc_year desc, pl_rade asc"
    )

    suspend fun refreshNasaCatalog(): Int = withContext(Dispatchers.IO) {
        poolMutex.withLock {
            candidatePool.clear()
            refillPoolLocked()
            candidatePool.size
        }
    }

    suspend fun discoverNewWorld(): RawExoCandidate? = withContext(Dispatchers.IO) {
        val aperture = globalKnowledge.starlinkMesh.value.virtualApertureKm

        val nextCandidate = poolMutex.withLock {
            if (candidatePool.isEmpty()) {
                refillPoolLocked()
            }
            if (candidatePool.isEmpty()) {
                // If user already cycled through all seen entries, reset seen history and refill next sector
                seenNames.clear()
                refillPoolLocked()
            }
            candidatePool.removeFirstOrNull()?.also { seenNames.add(it.name) }
        } ?: return@withContext null

        val signature = computePhysicalSignature(nextCandidate, aperture)
        nextCandidate.copy(signature = signature)
    }

    private fun refillPoolLocked() {
        val attempts = tapSectorQueries.size
        for (attempt in 0 until attempts) {
            val query = tapSectorQueries[sectorIndex % tapSectorQueries.size]
            sectorIndex = (sectorIndex + 1) % tapSectorQueries.size
            val fetched = fetchCandidatesFromNasaTap(query)
            val unseen = fetched.filter { it.name !in seenNames }.shuffled()
            if (unseen.isNotEmpty()) {
                unseen.forEach { candidatePool.addLast(it) }
                return
            }
        }
    }

    private fun fetchCandidatesFromNasaTap(query: String): List<RawExoCandidate> {
        return try {
            val url = "$baseTapUrl?query=${URLEncoder.encode(query, "UTF-8")}&format=json"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "OmniSovereignLab/2.1 (Android Exoplanet Surveyor)")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Timber.w("NASA TAP HTTP ${response.code}")
                    return emptyList()
                }
                val body = response.body?.string() ?: return emptyList()
                val json = gson.fromJson(body, JsonArray::class.java) ?: return emptyList()
                val results = mutableListOf<RawExoCandidate>()
                for (i in 0 until json.size()) {
                    val elem = json.get(i)
                    if (elem != null && elem.isJsonObject) {
                        mapJsonToCandidate(elem.asJsonObject)?.let { results.add(it) }
                    }
                }
                results
            }
        } catch (e: Exception) {
            Timber.e(e, "NASA TAP query failed")
            emptyList()
        }
    }

    /**
     * Computes a real astrophysical Earth Similarity / Habitability estimate from NASA TAP
     * radius (Earth radii) and equilibrium temperature (Kelvin).
     */
    private fun computePhysicalSignature(candidate: RawExoCandidate, aperture: Double): AtmosphericSignature {
        val r = candidate.radius.coerceAtLeast(0.1)
        val t = candidate.temp.coerceAtLeast(30.0)

        // Mathematical Earth Similarity Index (ESI) computed strictly from NASA TAP pl_rade & pl_eqt
        val esiRadius = (1.0 - abs(r - 1.0) / (r + 1.0)).coerceIn(0.0, 1.0).pow(0.57)
        val esiTemp = (1.0 - abs(t - 288.0) / (t + 288.0)).coerceIn(0.0, 1.0).pow(1.50)
        val bioIndex = (esiRadius * esiTemp).toFloat().coerceIn(0.02f, 0.96f)

        val isRocky = r <= 2.0
        val isTemperate = t in 200.0..330.0

        // NASA TAP pscomppars does not provide atmospheric O2/CH4/CO2 spectroscopy; leave 0f (unmeasured)
        return AtmosphericSignature(
            oxygenLevel = 0f,
            methaneLevel = 0f,
            co2Level = 0f,
            bioIndex = bioIndex,
            isAnomaly = isRocky && isTemperate && bioIndex >= 0.65f,
            source = "NASA_TAP_ESI",
            lensApertureKm = aperture
        )
    }

    private fun mapJsonToCandidate(obj: JsonObject): RawExoCandidate? {
        val name = obj.safeString("pl_name") ?: return null
        val hostStar = obj.safeString("hostname") ?: "Unknown Star"
        val ra = obj.safeDouble("ra") ?: 0.0
        val dec = obj.safeDouble("dec") ?: 0.0
        val period = obj.safeDouble("pl_orbper") ?: 0.0
        val radius = obj.safeDouble("pl_rade") ?: 1.0
        val temp = obj.safeDouble("pl_eqt") ?: 280.0
        val distParsecs = obj.safeDouble("sy_dist") ?: 10.0
        val facility = obj.safeString("disc_facility") ?: "NASA Exoplanet Archive"
        val year = obj.safeString("disc_year") ?: ""
        val telescopeLabel = if (year.isNotBlank()) "$facility ($year)" else facility

        return RawExoCandidate(
            name = name,
            hostStar = hostStar,
            ra = ra,
            dec = dec,
            period = period,
            radius = radius,
            temp = temp,
            distanceLy = distParsecs * 3.26156,
            disposition = "CONFIRMED NASA",
            telescope = telescopeLabel
        )
    }

    private fun JsonObject.safeString(key: String): String? {
        val el = get(key) ?: return null
        if (el.isJsonNull) return null
        return try {
            el.asString.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun JsonObject.safeDouble(key: String): Double? {
        val el = get(key) ?: return null
        if (el.isJsonNull) return null
        return try {
            el.asDouble.takeIf { it.isFinite() }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun performSovereignAnalysis(candidate: RawExoCandidate): String {
        val tempC = (candidate.temp - 273.15).toInt()
        val habPct = ((candidate.signature?.bioIndex ?: 0f) * 100).toInt()
        val prompt = """
            Analizează științific, concis în limba română (4-6 propoziții), exoplaneta reală ${candidate.name} din NASA Exoplanet Archive:
            - Stea gazdă: ${candidate.hostStar}
            - Descoperită de: ${candidate.telescope}
            - Rază: ${"%.2f".format(candidate.radius)} raze terestre
            - Temperatură de echilibru: ${candidate.temp.toInt()} K ($tempC °C)
            - Perioadă orbitală: ${"%.2f".format(candidate.period)} zile
            - Distanță: ${"%.1f".format(candidate.distanceLy)} ani-lumină
            - Indice similaritate terestră (ESI): $habPct%
            Explică tipul probabil al planetei, condițiile atmosferice și potențialul de locuibilitate.
        """.trimIndent()
        return omniAiService.generateSupremeInsight(prompt, OmniAiService.AiModel.GEMINI)
    }
}
