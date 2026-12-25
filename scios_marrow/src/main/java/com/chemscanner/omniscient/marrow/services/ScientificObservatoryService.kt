package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.GalacticObservatoryData
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.IssStationData
import com.chemscanner.omniscient.marrow.repository.SolarObservatoryData
import com.chemscanner.omniscient.marrow.utils.XilonProfManager
import com.google.gson.Gson
import com.google.gson.JsonArray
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
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Real Scientific Observatory Aggregator (NOAA SWPC, NASA Exoplanet Archive, WhereTheISS.at).
 * Zero random or hardcoded fallback measurements: unavailable feeds report 0 / UNAVAILABLE honestly.
 */
@Singleton
class ScientificObservatoryService @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService,
    private val xilonProf: XilonProfManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    private val gson = Gson()

    private var sdoJob: Job? = null
    private var galacticJob: Job? = null
    private var issJob: Job? = null

    fun updateSolarStatus(active: Boolean) {
        if (active) {
            confirmActivation("NOAA SWPC / SDO Solar Telemetry")
            startSdoMonitoring()
        } else {
            sdoJob?.cancel()
            sdoJob = null
        }
    }

    fun updateGalacticStatus(active: Boolean) {
        if (active) {
            confirmActivation("NASA TESS / GOES Proton Monitor")
            startGalacticMonitoring()
        } else {
            galacticJob?.cancel()
            galacticJob = null
        }
    }

    fun updateIssStatus(active: Boolean) {
        if (active) {
            confirmActivation("ISS Orbital Telemetry")
            issJob?.cancel()
            issJob = startIssMonitoring()
        } else {
            issJob?.cancel()
            issJob = null
        }
    }

    private fun confirmActivation(system: String) {
        scope.launch {
            withContext(Dispatchers.Main) {
                ttsService.speak("Xilon, sistemul $system este online.")
            }
        }
    }

    private fun startSdoMonitoring() {
        sdoJob?.cancel()
        sdoJob = scope.launch {
            while (isActive) {
                try {
                    val windSpeedKms = fetchRealNoaaSolarWindSpeed()
                    val sunspotNumber = fetchRealNoaaSunspotNumber()
                    val goesFlareClass = fetchRealGoesXrayClass()
                    val currentSpaceWeather = globalKnowledge.spaceWeather.value
                    val flareLabel = goesFlareClass ?: currentSpaceWeather.stormClass.ifBlank { "UNAVAILABLE" }

                    val solarData = SolarObservatoryData(
                        solarFlareClass = flareLabel,
                        sunspotCount = sunspotNumber,
                        solarWindSpeed = windSpeedKms,
                        coronalMassEjection = flareLabel.startsWith("X") || currentSpaceWeather.rawXRayFlux > 1e-4
                    )
                    globalKnowledge.updateSolarData(solarData)
                    if (windSpeedKms > 0f || sunspotNumber > 0) {
                        xilonProf.recordDiscovery(
                            "NOAA_SOLAR_LIVE",
                            "Flare: $flareLabel | Sunspots: $sunspotNumber | Wind: ${"%.0f".format(windSpeedKms)} km/s",
                            4
                        )
                    }
                } catch (e: Exception) {
                    Timber.w(e, "NOAA SWPC solar fetch failed")
                }
                delay(60_000)
            }
        }
    }

    private fun fetchRealNoaaSolarWindSpeed(): Float {
        return try {
            val req = Request.Builder()
                .url("https://services.swpc.noaa.gov/products/solar-wind/plasma-5-minute.json")
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return 0f
                val arr = JSONArray(resp.body?.string() ?: return 0f)
                // Row 0 is header ["time_tag","density","speed","temperature"]; scan backwards for latest valid speed
                for (i in arr.length() - 1 downTo 1) {
                    val row = arr.optJSONArray(i) ?: continue
                    val speed = row.optString(2, "").toFloatOrNull()
                    if (speed != null && speed > 0f) return speed
                }
                0f
            }
        } catch (e: Exception) {
            Timber.w("NOAA solar wind fetch unavailable: ${e.message}")
            0f
        }
    }

    private fun fetchRealNoaaSunspotNumber(): Int {
        return try {
            val req = Request.Builder()
                .url("https://services.swpc.noaa.gov/json/solar-cycle/observed-solar-cycle-indices.json")
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return 0
                val arr = JSONArray(resp.body?.string() ?: return 0)
                for (i in arr.length() - 1 downTo 0) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val ssn = obj.optDouble("ssn", Double.NaN)
                    if (!ssn.isNaN() && ssn >= 0.0) return ssn.toInt()
                }
                0
            }
        } catch (e: Exception) {
            Timber.w("NOAA sunspot fetch unavailable: ${e.message}")
            0
        }
    }

    private fun fetchRealGoesXrayClass(): String? {
        return try {
            val req = Request.Builder()
                .url("https://services.swpc.noaa.gov/json/goes/primary/xrays-6-hour.json")
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val arr = JSONArray(resp.body?.string() ?: return null)
                for (i in arr.length() - 1 downTo 0) {
                    val obj = arr.optJSONObject(i) ?: continue
                    if (obj.optString("energy") == "0.1-0.8nm") {
                        val flux = obj.optDouble("flux", Double.NaN)
                        if (!flux.isNaN() && flux > 0.0) {
                            return classifyXrayFlux(flux)
                        }
                    }
                }
                null
            }
        } catch (e: Exception) {
            Timber.w("NOAA GOES X-ray fetch unavailable: ${e.message}")
            null
        }
    }

    private fun classifyXrayFlux(flux: Double): String = when {
        flux >= 1e-4 -> "X${"%.1f".format(flux / 1e-4)}"
        flux >= 1e-5 -> "M${"%.1f".format(flux / 1e-5)}"
        flux >= 1e-6 -> "C${"%.1f".format(flux / 1e-6)}"
        flux >= 1e-7 -> "B${"%.1f".format(flux / 1e-7)}"
        else -> "A${"%.1f".format((flux / 1e-8).coerceAtLeast(0.1))}"
    }

    private fun startGalacticMonitoring() {
        galacticJob?.cancel()
        galacticJob = scope.launch {
            while (isActive) {
                try {
                    val tessCount = fetchRealTessCandidateCount()
                    val protonFlux = fetchRealGoesProtonFlux()
                    val latestJwst = globalKnowledge.jwstObservations.value.firstOrNull()?.targetName
                        ?: "No active JWST target"

                    val galacticData = GalacticObservatoryData(
                        lastHubbleTarget = latestJwst,
                        tessExoplanetCandidates = tessCount,
                        gaiaStarCount = 1_811_709_771L, // Published ESA Gaia DR3 catalog size
                        cosmicRayIntensity = protonFlux // Real NOAA GOES >=10 MeV integral proton flux (pfu)
                    )
                    globalKnowledge.updateGalacticData(galacticData)
                } catch (e: Exception) {
                    Timber.w(e, "Galactic observatory sync failed")
                }
                delay(300_000)
            }
        }
    }

    private fun fetchRealGoesProtonFlux(): Float {
        return try {
            val req = Request.Builder()
                .url("https://services.swpc.noaa.gov/json/goes/primary/integral-protons-1-day.json")
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return 0f
                val arr = JSONArray(resp.body?.string() ?: return 0f)
                for (i in arr.length() - 1 downTo 0) {
                    val obj = arr.optJSONObject(i) ?: continue
                    if (obj.optString("energy") == ">=10 MeV") {
                        val flux = obj.optDouble("flux", Double.NaN)
                        if (!flux.isNaN() && flux >= 0.0) return flux.toFloat()
                    }
                }
                0f
            }
        } catch (e: Exception) {
            Timber.w("NOAA GOES proton flux unavailable: ${e.message}")
            0f
        }
    }

    private fun startIssMonitoring(): Job {
        return scope.launch {
            var cachedCrewCount = fetchRealIssCrewCount()
            var lastCrewCheck = System.currentTimeMillis()

            while (isActive) {
                try {
                    val now = System.currentTimeMillis()
                    if (cachedCrewCount == 0 || now - lastCrewCheck > 3_600_000L) {
                        cachedCrewCount = fetchRealIssCrewCount()
                        lastCrewCheck = now
                    }

                    val url = "https://api.wheretheiss.at/v1/satellites/25544"
                    val request = Request.Builder()
                        .url(url)
                        .header("User-Agent", "OmniSovereignLab/2.1")
                        .build()
                    client.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val body = response.body?.string() ?: ""
                            val json = JSONObject(body)
                            val lat = json.getDouble("latitude")
                            val lon = json.getDouble("longitude")
                            val isOverRomania = lat in 43.6..48.3 && lon in 20.2..29.7

                            val issData = IssStationData(
                                altitude = json.getDouble("altitude").toFloat(),
                                velocity = json.getDouble("velocity").toFloat(),
                                crewCount = cachedCrewCount,
                                currentCountryOver = if (isOverRomania) "ROMANIA"
                                else "LAT ${"%.2f".format(lat)}, LON ${"%.2f".format(lon)}"
                            )
                            globalKnowledge.updateIssData(issData)
                            if (isOverRomania) {
                                withContext(Dispatchers.Main) {
                                    ttsService.speak("Xilon, ISS este deasupra României.")
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    Timber.w("ISS live telemetry unavailable: ${e.message}")
                }
                delay(20_000)
            }
        }
    }

    private fun fetchRealIssCrewCount(): Int {
        return try {
            val req = Request.Builder()
                .url("https://corquaid.github.io/international-space-station-APIs/JSON/people-in-space.json")
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return 0
                val root = JSONObject(resp.body?.string() ?: return 0)
                val people = root.optJSONArray("people") ?: return 0
                var issCount = 0
                for (i in 0 until people.length()) {
                    val p = people.optJSONObject(i) ?: continue
                    if (p.optString("craft").equals("ISS", ignoreCase = true)) {
                        issCount++
                    }
                }
                issCount
            }
        } catch (e: Exception) {
            Timber.w("ISS crew feed unavailable: ${e.message}")
            0
        }
    }

    private fun fetchRealTessCandidateCount(): Int {
        val query = "select count(*) as cnt from toi"
        val url = "https://exoplanetarchive.ipac.caltech.edu/TAP/sync?query=${URLEncoder.encode(query, "UTF-8")}&format=json"
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: return 0
                    val jsonArray = gson.fromJson(body, JsonArray::class.java)
                    if (jsonArray != null && jsonArray.size() > 0) {
                        val obj = jsonArray.get(0).asJsonObject
                        obj.get("cnt")?.asInt ?: obj.get("count")?.asInt ?: 0
                    } else 0
                } else 0
            }
        } catch (e: Exception) {
            Timber.w("NASA TESS TOI count unavailable: ${e.message}")
            0
        }
    }
}
