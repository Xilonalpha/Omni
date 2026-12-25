package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.google.gson.Gson
import com.google.gson.stream.JsonReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.cbrt
import kotlin.math.pow

data class RomanObservationItem(
    val id: String,
    val title: String,
    val dateUtc: String,
    val description: String,
    val source: String,
    val imageUrl: String? = null,
    val externalUrl: String? = null
)

data class Exoplanet2026Item(
    val planetName: String,
    val hostStar: String,
    val discoveryYear: Int,
    val method: String,
    val orbitalPeriodDays: Double?,
    val radiusEarth: Double?,
    val distanceParsecs: Double?
)

data class LigoWaveEvent(
    val id: String,
    val sourceApi: String,
    val utcTime: String,
    val catalogOrCategory: String,
    val instruments: String,
    val mass1Solar: Double? = null,
    val mass2Solar: Double? = null,
    val distanceMpc: Double? = null,
    val snr: Double? = null,
    val falseAlarmRateHz: Double? = null,
    val labels: String = ""
)

data class Satellite2026Item(
    val name: String,
    val internationalDesignator: String,
    val noradCatId: Int,
    val epochUtc: String,
    val inclinationDeg: Double,
    val eccentricity: Double,
    val meanMotionRevPerDay: Double,
    val periodMinutes: Double,
    val approxAltitudeKm: Double,
    val groupLabel: String
)

data class Observatory2026Snapshot(
    val romanMedia: List<RomanObservationItem> = emptyList(),
    val romanNews: List<RomanObservationItem> = emptyList(),
    val recentExoplanets: List<Exoplanet2026Item> = emptyList(),
    val ligoEvents: List<LigoWaveEvent> = emptyList(),
    val satellites2026: List<Satellite2026Item> = emptyList(),
    val scienceSatellites: List<Satellite2026Item> = emptyList(),
    val lastSyncUtc: String? = null,
    val errors: List<String> = emptyList()
)

/**
 * REAL-TIME 2026 OBSERVATORY SERVICE (100% REAL PUBLIC SCIENTIFIC APIS — ZERO FAKE DATA).
 *
 * Official keyless data sources:
 * - NASA Images API (Nancy Grace Roman Space Telescope)
 * - Spaceflight News API v4 (Real 2026 Roman Mission Reports)
 * - NASA Caltech Exoplanet Archive TAP API (2025-2026 confirmed exoplanets)
 * - LIGO GraceDB Public Superevents API + GWOSC Event Catalog API
 * - CelesTrak NORAD GP JSON API (2026 last-30-days launches + active space science satellites)
 */
@Singleton
class Observatory2026Service @Inject constructor(
    private val baseOkHttpClient: OkHttpClient,
    private val gson: Gson,
    private val globalKnowledge: GlobalKnowledgeRepository
) {
    private val client: OkHttpClient by lazy {
        baseOkHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .callTimeout(35, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    companion object {
        private const val NASA_ROMAN_IMAGES_URL =
            "https://images-api.nasa.gov/search?q=Nancy+Grace+Roman+Space+Telescope&media_type=image&page_size=12"
        private const val ROMAN_NEWS_API_URL =
            "https://api.spaceflightnewsapi.net/v4/articles/?search=Nancy%20Grace%20Roman&limit=8"
        private const val NASA_EXOPLANETS_2026_URL =
            "https://exoplanetarchive.ipac.caltech.edu/TAP/sync?query=select+top+12+pl_name,hostname,disc_year,discoverymethod,pl_orbper,pl_rade,sy_dist+from+pscomppars+where+disc_year%3E=2025+order+by+disc_year+desc&format=json"

        private const val LIGO_GRACEDB_SUPEREVENTS_URL =
            "https://gracedb.ligo.org/api/superevents/?format=json&count=15"
        private const val GWOSC_API_V2_EVENTS_URL =
            "https://gwosc.org/api/v2/events?page=1&pagesize=20"
        private const val GWOSC_GWTC_LEGACY_URL =
            "https://gwosc.org/eventapi/jsonfull/GWTC/"

        private const val CELESTRAK_NEW_2026_URL =
            "https://celestrak.org/NORAD/elements/gp.php?GROUP=last-30-days&FORMAT=json"
        private const val CELESTRAK_SCIENCE_URL =
            "https://celestrak.org/NORAD/elements/gp.php?GROUP=science&FORMAT=json"

        private const val EARTH_MU_KM3_S2 = 398600.4418
        private const val EARTH_RADIUS_KM = 6371.0
        private const val GPS_EPOCH_UNIX_SEC = 315964800L
        private const val GPS_LEAP_SECONDS = 18L
    }

    suspend fun fetchAllReal2026Data(): Observatory2026Snapshot = withContext(Dispatchers.IO) {
        val errors = mutableListOf<String>()

        coroutineScope {
            val romanMediaJob = async { fetchNasaRomanImages(errors) }
            val romanNewsJob = async { fetchRomanMissionNews(errors) }
            val exoplanetsJob = async { fetchRecentExoplanets(errors) }
            val ligoJob = async { fetchLigoRealEvents(errors) }
            val sat2026Job = async { fetchCelesTrakGroup(CELESTRAK_NEW_2026_URL, "Lansări Recente 2026", 45, errors) }
            val satScienceJob = async { fetchCelesTrakGroup(CELESTRAK_SCIENCE_URL, "Sateliți Științifici Activi", 30, errors) }

            val romanMedia = romanMediaJob.await()
            val romanNews = romanNewsJob.await()
            val exoplanets = exoplanetsJob.await()
            val ligoEvents = ligoJob.await()
            val sat2026 = sat2026Job.await()
            val satScience = satScienceJob.await()

            val utcNow = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(Date())

            globalKnowledge.logEvent(
                "OBSERVATORY_2026",
                "Sync Real: Roman=${romanMedia.size + romanNews.size}, LIGO=${ligoEvents.size}, Sat2026=${sat2026.size}",
                4
            )

            Observatory2026Snapshot(
                romanMedia = romanMedia,
                romanNews = romanNews,
                recentExoplanets = exoplanets,
                ligoEvents = ligoEvents,
                satellites2026 = sat2026,
                scienceSatellites = satScience,
                lastSyncUtc = utcNow,
                errors = errors
            )
        }
    }

    // ==================== NANCY GRACE ROMAN SPACE TELESCOPE (NASA) ====================

    private fun fetchNasaRomanImages(errors: MutableList<String>): List<RomanObservationItem> {
        return try {
            val req = Request.Builder()
                .url(NASA_ROMAN_IMAGES_URL)
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    errors.add("NASA Roman Images HTTP ${resp.code}")
                    return emptyList()
                }
                val body = resp.body?.string() ?: return emptyList()
                val items = JSONObject(body)
                    .optJSONObject("collection")
                    ?.optJSONArray("items") ?: return emptyList()

                val list = mutableListOf<RomanObservationItem>()
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    val data = item.optJSONArray("data")?.optJSONObject(0) ?: continue
                    val thumb = item.optJSONArray("links")?.optJSONObject(0)?.optString("href")
                    val nasaId = data.optString("nasa_id", "ROMAN-$i")
                    val title = data.optString("title", "").trim()
                    if (title.isEmpty()) continue
                    val desc = data.optString("description", "").trim()
                    val date = data.optString("date_created", "").take(10)

                    list.add(
                        RomanObservationItem(
                            id = nasaId,
                            title = title,
                            dateUtc = date,
                            description = desc.take(320),
                            source = "NASA Images Archive ($nasaId)",
                            imageUrl = thumb
                        )
                    )
                }
                list
            }
        } catch (e: Exception) {
            Timber.w("NASA Roman Images error: ${e.message}")
            errors.add("NASA Roman Images: ${e.message}")
            emptyList()
        }
    }

    private fun fetchRomanMissionNews(errors: MutableList<String>): List<RomanObservationItem> {
        return try {
            val req = Request.Builder()
                .url(ROMAN_NEWS_API_URL)
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    errors.add("SpaceflightNews Roman HTTP ${resp.code}")
                    return emptyList()
                }
                val body = resp.body?.string() ?: return emptyList()
                val results = JSONObject(body).optJSONArray("results") ?: return emptyList()
                val list = mutableListOf<RomanObservationItem>()
                for (i in 0 until results.length()) {
                    val obj = results.optJSONObject(i) ?: continue
                    list.add(
                        RomanObservationItem(
                            id = obj.optString("id", "NEWS-$i"),
                            title = obj.optString("title", "Roman Update"),
                            dateUtc = obj.optString("published_at", "").take(10),
                            description = obj.optString("summary", "").trim().take(320),
                            source = obj.optString("news_site", "Spaceflight News"),
                            imageUrl = obj.optString("image_url").takeIf { it.isNotBlank() },
                            externalUrl = obj.optString("url").takeIf { it.isNotBlank() }
                        )
                    )
                }
                list
            }
        } catch (e: Exception) {
            Timber.w("Roman Mission News error: ${e.message}")
            errors.add("Știri Misiune Roman: ${e.message}")
            emptyList()
        }
    }

    private fun fetchRecentExoplanets(errors: MutableList<String>): List<Exoplanet2026Item> {
        return try {
            val req = Request.Builder()
                .url(NASA_EXOPLANETS_2026_URL)
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    errors.add("NASA Exoplanet Archive HTTP ${resp.code}")
                    return emptyList()
                }
                val body = resp.body?.string() ?: return emptyList()
                val arr = JSONArray(body)
                val list = mutableListOf<Exoplanet2026Item>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    list.add(
                        Exoplanet2026Item(
                            planetName = obj.optString("pl_name", "Unknown"),
                            hostStar = obj.optString("hostname", "Unknown"),
                            discoveryYear = obj.optInt("disc_year", 2025),
                            method = obj.optString("discoverymethod", "N/A"),
                            orbitalPeriodDays = obj.optDouble("pl_orbper").takeIf { !it.isNaN() },
                            radiusEarth = obj.optDouble("pl_rade").takeIf { !it.isNaN() },
                            distanceParsecs = obj.optDouble("sy_dist").takeIf { !it.isNaN() }
                        )
                    )
                }
                list
            }
        } catch (e: Exception) {
            Timber.w("NASA Exoplanet Archive error: ${e.message}")
            errors.add("NASA Exoplanet Archive: ${e.message}")
            emptyList()
        }
    }

    // ==================== LIGO / VIRGO / KAGRA (REAL GRAVITATIONAL WAVES) ====================

    private fun fetchLigoRealEvents(errors: MutableList<String>): List<LigoWaveEvent> {
        val combined = mutableListOf<LigoWaveEvent>()

        // 1. LIGO GraceDB public low-latency superevents
        combined.addAll(fetchLigoGraceDbSuperevents())

        // 2. GWOSC official open science catalog events
        val gwoscEvents = fetchGwoscEvents()
        if (gwoscEvents.isEmpty() && combined.isEmpty()) {
            errors.add("LIGO GraceDB / GWOSC indisponibile momentan (nicio dată falsă generată).")
        } else {
            combined.addAll(gwoscEvents)
        }

        return combined.distinctBy { it.id }
    }

    private fun fetchLigoGraceDbSuperevents(): List<LigoWaveEvent> {
        return try {
            val req = Request.Builder()
                .url(LIGO_GRACEDB_SUPEREVENTS_URL)
                .header("Accept", "application/json")
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                val arr = JSONObject(body).optJSONArray("superevents") ?: return emptyList()
                val list = mutableListOf<LigoWaveEvent>()
                for (i in 0 until arr.length()) {
                    val se = arr.optJSONObject(i) ?: continue
                    val id = se.optString("superevent_id", "").trim()
                    if (id.isEmpty()) continue
                    val gps = se.optDouble("t_0", Double.NaN)
                    val far = se.optDouble("far", Double.NaN).takeIf { !it.isNaN() }
                    val category = se.optString("category", "Superevent")
                    val labelsArr = se.optJSONArray("labels")
                    val labels = buildList {
                        if (labelsArr != null) {
                            for (j in 0 until labelsArr.length()) {
                                add(labelsArr.optString(j))
                            }
                        }
                    }.take(4).joinToString(", ")

                    val prefData = se.optJSONObject("preferred_event_data")
                    val instruments = prefData?.optString("instruments", "H1,L1,V1") ?: "LIGO/Virgo/KAGRA"

                    list.add(
                        LigoWaveEvent(
                            id = id,
                            sourceApi = "LIGO GraceDB (Live)",
                            utcTime = if (!gps.isNaN()) gpsToUtcString(gps) else se.optString("created", "N/A"),
                            catalogOrCategory = category,
                            instruments = instruments,
                            falseAlarmRateHz = far,
                            labels = labels
                        )
                    )
                }
                list
            }
        } catch (e: Exception) {
            Timber.w("LIGO GraceDB fetch skipped: ${e.message}")
            emptyList()
        }
    }

    private fun fetchGwoscEvents(): List<LigoWaveEvent> {
        // Primary: GWOSC API v2
        try {
            val req = Request.Builder()
                .url(GWOSC_API_V2_EVENTS_URL)
                .header("Accept", "application/json")
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string()
                    if (!body.isNullOrBlank()) {
                        val root = JSONObject(body)
                        val results = root.optJSONArray("results")
                        if (results != null && results.length() > 0) {
                            val list = mutableListOf<LigoWaveEvent>()
                            for (i in 0 until results.length()) {
                                val ev = results.optJSONObject(i) ?: continue
                                val name = ev.optString("name", ev.optString("shortName", "")).trim()
                                if (name.isEmpty()) continue
                                val gps = ev.optDouble("gps", Double.NaN)
                                val catalog = ev.optString("catalog", "GWTC")
                                list.add(
                                    LigoWaveEvent(
                                        id = name,
                                        sourceApi = "GWOSC v2 Official",
                                        utcTime = if (!gps.isNaN()) gpsToUtcString(gps) else "N/A",
                                        catalogOrCategory = catalog,
                                        instruments = "LIGO-Hanford / Livingston / Virgo / KAGRA",
                                        mass1Solar = ev.optDouble("mass_1_source").takeIf { !it.isNaN() },
                                        mass2Solar = ev.optDouble("mass_2_source").takeIf { !it.isNaN() },
                                        distanceMpc = ev.optDouble("luminosity_distance").takeIf { !it.isNaN() },
                                        snr = ev.optDouble("network_matched_filter_snr").takeIf { !it.isNaN() },
                                        falseAlarmRateHz = ev.optDouble("far").takeIf { !it.isNaN() }
                                    )
                                )
                            }
                            if (list.isNotEmpty()) return list
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Timber.w("GWOSC v2 skipped: ${e.message}")
        }

        // Secondary: GWOSC GWTC eventapi JSON
        return try {
            val req = Request.Builder()
                .url(GWOSC_GWTC_LEGACY_URL)
                .header("Accept", "application/json")
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                val eventsObj = JSONObject(body).optJSONObject("events") ?: return emptyList()
                val keys = eventsObj.keys()
                val list = mutableListOf<LigoWaveEvent>()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val ev = eventsObj.optJSONObject(key) ?: continue
                    val name = ev.optString("commonName", key)
                    val gps = ev.optDouble("GPS", Double.NaN)
                    list.add(
                        LigoWaveEvent(
                            id = name,
                            sourceApi = "GWOSC GWTC Official",
                            utcTime = if (!gps.isNaN()) gpsToUtcString(gps) else "N/A",
                            catalogOrCategory = ev.optString("catalog.shortName", "GWTC"),
                            instruments = "LIGO / Virgo / KAGRA",
                            mass1Solar = ev.optDouble("mass_1_source").takeIf { !it.isNaN() },
                            mass2Solar = ev.optDouble("mass_2_source").takeIf { !it.isNaN() },
                            distanceMpc = ev.optDouble("luminosity_distance").takeIf { !it.isNaN() },
                            snr = ev.optDouble("network_matched_filter_snr").takeIf { !it.isNaN() },
                            falseAlarmRateHz = ev.optDouble("far").takeIf { !it.isNaN() }
                        )
                    )
                }
                list.sortedByDescending { it.utcTime }.take(20)
            }
        } catch (e: Exception) {
            Timber.w("GWOSC legacy fetch skipped: ${e.message}")
            emptyList()
        }
    }

    // ==================== 2026 SATELLITES (REAL CELESTRAK / NORAD GP) ====================

    private fun fetchCelesTrakGroup(
        url: String,
        groupLabel: String,
        maxItems: Int,
        errors: MutableList<String>
    ): List<Satellite2026Item> {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    errors.add("CelesTrak ($groupLabel) HTTP ${resp.code}")
                    return emptyList()
                }
                val stream = resp.body?.byteStream() ?: return emptyList()
                val list = mutableListOf<Satellite2026Item>()

                JsonReader(InputStreamReader(stream, "UTF-8")).use { reader ->
                    reader.beginArray()
                    while (reader.hasNext() && list.size < maxItems) {
                        val sat = gson.fromJson<Map<String, Any>>(reader, Map::class.java)
                        val name = (sat["OBJECT_NAME"] as? String)?.trim() ?: continue
                        val designator = (sat["OBJECT_ID"] as? String)?.trim() ?: "N/A"
                        val noradId = (sat["NORAD_CAT_ID"] as? Number)?.toInt() ?: 0
                        val epoch = (sat["EPOCH"] as? String)?.take(19)?.replace("T", " ") ?: "N/A"
                        val inclination = (sat["INCLINATION"] as? Number)?.toDouble() ?: 0.0
                        val ecc = (sat["ECCENTRICITY"] as? Number)?.toDouble() ?: 0.0
                        val meanMotion = (sat["MEAN_MOTION"] as? Number)?.toDouble() ?: 15.0

                        val periodMin = if (meanMotion > 0.0) 1440.0 / meanMotion else 0.0
                        val nRadPerSec = (meanMotion * 2.0 * Math.PI) / 86400.0
                        val semiMajorAxisKm = if (nRadPerSec > 0.0) {
                            cbrt(EARTH_MU_KM3_S2 / nRadPerSec.pow(2.0))
                        } else {
                            EARTH_RADIUS_KM
                        }
                        val altitudeKm = (semiMajorAxisKm - EARTH_RADIUS_KM).coerceAtLeast(0.0)

                        list.add(
                            Satellite2026Item(
                                name = name,
                                internationalDesignator = designator,
                                noradCatId = noradId,
                                epochUtc = epoch,
                                inclinationDeg = inclination,
                                eccentricity = ecc,
                                meanMotionRevPerDay = meanMotion,
                                periodMinutes = periodMin,
                                approxAltitudeKm = altitudeKm,
                                groupLabel = groupLabel
                            )
                        )
                    }
                }
                list
            }
        } catch (e: Exception) {
            Timber.w("CelesTrak ($groupLabel) error: ${e.message}")
            errors.add("CelesTrak ($groupLabel): ${e.message}")
            emptyList()
        }
    }

    private fun gpsToUtcString(gpsSeconds: Double): String {
        val unixMillis = ((gpsSeconds.toLong() + GPS_EPOCH_UNIX_SEC - GPS_LEAP_SECONDS) * 1000L)
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(unixMillis))
    }
}
