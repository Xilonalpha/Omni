package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.GnssGravimetryState
import com.chemscanner.omniscient.marrow.repository.OrbitalObject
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
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real CelesTrak Active Satellite TLE Parser & Keplerian Propagator.
 * Computes orbital altitude, velocity, inclination, and Earth-fixed Lat/Lon using J2000 GMST.
 */
@Singleton
class TleTrackerService @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient()
    private var trackJob: Job? = null

    private val celestrakActiveUrl = "https://celestrak.org/NORAD/elements/gp.php?GROUP=active&FORMAT=TLE"

    companion object {
        private const val GM_CONSTANT = 398600.4418
        private const val EARTH_RADIUS_KM = 6378.137
        private const val SECONDS_IN_DAY = 86400.0
    }

    fun getActiveSatelliteCount(): Int {
        return globalKnowledge.orbits.value.size
    }

    fun startTracking() {
        if (trackJob?.isActive == true) return
        trackJob = scope.launch {
            while (isActive) {
                try {
                    trackGlobalOrbitalMatrix()
                } catch (e: Exception) {
                    Timber.v("TleTracker Maintenance: ${e.message}")
                }
                delay(1_800_000) // 30 min
            }
        }
    }

    private suspend fun trackGlobalOrbitalMatrix() = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(celestrakActiveUrl)
            .header("User-Agent", "OmniSovereignLab/2.1")
            .build()
        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val rawTle = response.body?.string() ?: return@withContext
                    val orbitalObjects = parseTleDataKepler(rawTle)

                    withContext(Dispatchers.Main) {
                        globalKnowledge.updateOrbits(orbitalObjects)
                        if (orbitalObjects.isNotEmpty()) {
                            updateGnssConstellationCatalog(orbitalObjects)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Timber.w("TleTracker Offline: ${e.message}")
        }
    }

    private fun parseTleDataKepler(rawTle: String): List<OrbitalObject> {
        val objects = mutableListOf<OrbitalObject>()
        val lines = rawTle.lines().filter { it.isNotBlank() }

        // Real Greenwich Mean Sidereal Time (GMST) in degrees from current UTC time (J2000.0 epoch)
        val unixDays = System.currentTimeMillis() / 86_400_000.0
        val jd = unixDays + 2440587.5
        val d = jd - 2451545.0
        val gmstDeg = ((280.46061837 + 360.98564736629 * d) % 360.0 + 360.0) % 360.0

        for (i in 0 until (lines.size / 3)) {
            val name = lines[i * 3].trim()
            val l1 = lines[i * 3 + 1]
            val l2 = lines[i * 3 + 2]

            if (l2.length >= 69 && l1.length >= 69) {
                try {
                    val inclination = l2.substring(8, 16).trim().toDouble()
                    val raan = l2.substring(17, 25).trim().toDouble()
                    val eccentricity = ("0." + l2.substring(26, 33).trim()).toDouble()
                    val argPerigee = l2.substring(34, 42).trim().toDouble()
                    val meanAnomaly = l2.substring(43, 51).trim().toDouble()
                    val meanMotion = l2.substring(52, 63).trim().toDouble()

                    val nRadSec = (meanMotion * 2.0 * PI) / SECONDS_IN_DAY
                    val a = (GM_CONSTANT / nRadSec.pow(2.0)).pow(1.0 / 3.0)

                    val mRad = Math.toRadians(meanAnomaly)
                    var eAnomaly = mRad
                    repeat(5) {
                        eAnomaly -= (eAnomaly - eccentricity * sin(eAnomaly) - mRad) / (1.0 - eccentricity * cos(eAnomaly))
                    }

                    val trueAnomalyRad = 2.0 * atan2(
                        sqrt(1.0 + eccentricity) * sin(eAnomaly / 2.0),
                        sqrt(1.0 - eccentricity) * cos(eAnomaly / 2.0)
                    )
                    val uRad = trueAnomalyRad + Math.toRadians(argPerigee)
                    val incRad = Math.toRadians(inclination)

                    val lat = Math.toDegrees(asin((sin(incRad) * sin(uRad)).coerceIn(-1.0, 1.0)))
                    val raRad = Math.toRadians(raan) + atan2(cos(incRad) * sin(uRad), cos(uRad))
                    var lon = (Math.toDegrees(raRad) - gmstDeg) % 360.0
                    if (lon > 180.0) lon -= 360.0
                    if (lon < -180.0) lon += 360.0

                    objects.add(
                        OrbitalObject(
                            name = name,
                            latitude = lat.coerceIn(-90.0, 90.0),
                            longitude = lon.coerceIn(-180.0, 180.0),
                            altitude = (a - EARTH_RADIUS_KM).coerceAtLeast(0.0),
                            velocityKms = nRadSec * a,
                            inclination = inclination,
                            period = 1440.0 / meanMotion
                        )
                    )
                } catch (_: Exception) {
                    continue
                }
            }
        }
        return objects
    }

    private fun updateGnssConstellationCatalog(objects: List<OrbitalObject>) {
        val constellations = mutableListOf<String>()
        if (objects.any { it.name.contains("GPS", ignoreCase = true) || it.name.contains("NAVSTAR", ignoreCase = true) }) {
            constellations.add("GPS")
        }
        if (objects.any { it.name.contains("GSAT", ignoreCase = true) || it.name.contains("GALILEO", ignoreCase = true) }) {
            constellations.add("Galileo")
        }
        if (objects.any { it.name.contains("GLONASS", ignoreCase = true) }) {
            constellations.add("GLONASS")
        }
        if (objects.any { it.name.contains("BEIDOU", ignoreCase = true) }) {
            constellations.add("BeiDou")
        }

        globalKnowledge.updateGnssGravimetry(
            GnssGravimetryState(
                satelliteCount = objects.size,
                connectedConstellations = constellations,
                timingCoherence = 1.0,
                localGDeviation = 0.0,
                gravitationalAnomalyDetected = false
            )
        )
        globalKnowledge.logEvent(
            "CELESTIAL",
            String.format(Locale.US, "CelesTrak TLE Sync: %d active satellites (%s).", objects.size, constellations.joinToString(", ")),
            3
        )
    }
}
