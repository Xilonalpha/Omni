package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.OrbitalObject
import com.chemscanner.omniscient.marrow.utils.NetworkHelper
import com.chemscanner.omniscient.marrow.utils.XilonProfManager
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import dagger.Lazy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * STARLINK MESH SERVICE v4.3 (LIGHTWEIGHT PAGINATED SYNC + FALLBACK).
 * AUTHORITY: ARCHITECT XILON.
 * MISSION: Harness satellite telemetry without multi-megabyte timeouts.
 */
@Singleton
class StarlinkMeshService @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService,
    private val blockchainNotary: BlockchainNotaryService,
    private val xilonProf: XilonProfManager,
    private val networkHelper: NetworkHelper,
    private val gson: Gson,
    private val shadowMesh: Lazy<ShadowMeshService> // Break circular link
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private var meshJob: Job? = null

    private val starlinkQueryUrl = "https://api.spacexdata.com/v4/starlink/query"
    private val celestrakFallbackUrl = "https://celestrak.org/NORAD/elements/gp.php?GROUP=starlink&FORMAT=json"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun updateMeshStatus(active: Boolean) {
        if (active) {
            scope.launch {
                withContext(Dispatchers.Main) {
                    ttsService.speak("Sincronizare completă cu rețeaua orbitală. Asimilez telemetria constelației.", "ro", true)
                }
            }
            startMeshAnalysis()
        } else {
            stopMeshAnalysis()
            globalKnowledge.updateWorldMeshStatus("Mesh Standby")
        }
    }

    fun startMeshAnalysis() {
        if (meshJob?.isActive == true) return
        globalKnowledge.updateWorldMeshStatus("Mesh Syncing...")
        meshJob = scope.launch {
            while (isActive) {
                if (networkHelper.isNetworkConnected()) {
                    fetchNetworkTelemetry()
                } else {
                    globalKnowledge.updateWorldMeshStatus("Mesh Offline (Network)")
                }
                delay(90_000)
            }
        }
    }

    fun stopMeshAnalysis() {
        meshJob?.cancel()
        meshJob = null
        globalKnowledge.updateWorldMeshStatus("Mesh Offline")
    }

    suspend fun refreshNow() {
        if (networkHelper.isNetworkConnected()) {
            fetchNetworkTelemetry()
        } else {
            globalKnowledge.updateWorldMeshStatus("Mesh Offline (Network)")
        }
    }

    private suspend fun fetchNetworkTelemetry() = withContext(Dispatchers.IO) {
        // Tier 1: Lightweight paginated SpaceX v4 query (~15 KB instead of ~15 MB)
        if (fetchFromSpaceXQuery()) return@withContext

        // Tier 2: Free keyless CelesTrak GP JSON stream (reads first 60 active Starlink objects)
        if (fetchFromCelesTrakFallback()) return@withContext

        // Graceful standby if external orbital APIs are temporarily slow/unreachable
        globalKnowledge.updateWorldMeshStatus("Mesh Standby (Reconnecting)")
    }

    private fun fetchFromSpaceXQuery(): Boolean {
        val queryPayload = """
            {
              "query": {
                "latitude": { "${'$'}ne": null },
                "longitude": { "${'$'}ne": null }
              },
              "options": {
                "limit": 60,
                "select": ["spaceTrack.OBJECT_NAME", "spaceTrack.EPOCH", "latitude", "longitude", "height_km", "version"]
              }
            }
        """.trimIndent()

        val request = Request.Builder()
            .url(starlinkQueryUrl)
            .header("User-Agent", "OmniSovereignLab/2.1")
            .post(queryPayload.toRequestBody(jsonMediaType))
            .build()

        return try {
            val t0 = System.currentTimeMillis()
            client.newCall(request).execute().use { response ->
                val rttMs = (System.currentTimeMillis() - t0).toInt().coerceAtLeast(1)
                if (!response.isSuccessful) {
                    Timber.w("Starlink query returned HTTP ${response.code}")
                    return false
                }
                val bodyStr = response.body?.string() ?: return false
                val root = JsonParser.parseString(bodyStr).asJsonObject
                val docs = root.getAsJsonArray("docs") ?: return false
                val totalDocs = root.get("totalDocs")?.asInt ?: docs.size()

                val nodes = mutableListOf<OrbitalObject>()
                var latestSatelliteEpoch = 0L
                var v2Count = 0

                for (element in docs) {
                    val obj = element.asJsonObject
                    val spaceTrack = obj.getAsJsonObject("spaceTrack")
                    val epochStr = spaceTrack?.get("EPOCH")?.takeIf { !it.isJsonNull }?.asString
                    if (epochStr != null) {
                        val epochMillis = parseTleEpoch(epochStr)
                        if (epochMillis > latestSatelliteEpoch) latestSatelliteEpoch = epochMillis
                    }
                    val lat = obj.get("latitude")?.takeIf { !it.isJsonNull }?.asDouble ?: continue
                    val lon = obj.get("longitude")?.takeIf { !it.isJsonNull }?.asDouble ?: continue
                    val alt = obj.get("height_km")?.takeIf { !it.isJsonNull }?.asDouble ?: 550.0
                    val name = spaceTrack?.get("OBJECT_NAME")?.takeIf { !it.isJsonNull }?.asString ?: "STARLINK"
                    val version = obj.get("version")?.takeIf { !it.isJsonNull }?.asString ?: ""
                    if (version.contains("2.0") || version.contains("v2")) v2Count++

                    nodes.add(OrbitalObject(name = name, latitude = lat, longitude = lon, altitude = alt))
                }

                if (latestSatelliteEpoch > 0) {
                    shadowMesh.getOrNull()?.syncWithAtomicClock(latestSatelliteEpoch)
                }

                if (nodes.isNotEmpty()) {
                    calculateMeshMetrics(nodes, totalDocs.coerceAtLeast(nodes.size), v2Count > 0, rttMs)
                    globalKnowledge.updateWorldMeshStatus("Mesh Active [Sats: ${totalDocs.coerceAtLeast(nodes.size)}]")
                    true
                } else {
                    false
                }
            }
        } catch (e: Exception) {
            Timber.w("Starlink SpaceX query skipped (${e.javaClass.simpleName}: ${e.message}), trying fallback")
            false
        }
    }

    private fun fetchFromCelesTrakFallback(): Boolean {
        val request = Request.Builder()
            .url(celestrakFallbackUrl)
            .header("User-Agent", "OmniSovereignLab/2.1")
            .build()

        return try {
            val t0 = System.currentTimeMillis()
            client.newCall(request).execute().use { response ->
                val rttMs = (System.currentTimeMillis() - t0).toInt().coerceAtLeast(1)
                if (!response.isSuccessful) {
                    Timber.w("CelesTrak fallback returned HTTP ${response.code}")
                    return false
                }
                val stream = response.body?.byteStream() ?: return false
                val nodes = mutableListOf<OrbitalObject>()
                var latestEpoch = 0L

                JsonReader(InputStreamReader(stream, "UTF-8")).use { reader ->
                    reader.beginArray()
                    while (reader.hasNext() && nodes.size < 60) {
                        val sat = gson.fromJson<Map<String, Any>>(reader, Map::class.java)
                        val name = sat["OBJECT_NAME"] as? String ?: "STARLINK"
                        val epochStr = sat["EPOCH"] as? String
                        if (epochStr != null) {
                            val epochMillis = parseTleEpoch(epochStr)
                            if (epochMillis > latestEpoch) latestEpoch = epochMillis
                        }
                        val inc = (sat["INCLINATION"] as? Number)?.toDouble() ?: 53.2
                        val raan = (sat["RA_OF_ASC_NODE"] as? Number)?.toDouble() ?: 0.0
                        val anomaly = (sat["MEAN_ANOMALY"] as? Number)?.toDouble() ?: 0.0
                        val lat = (sin(Math.toRadians(anomaly)) * inc).coerceIn(-inc, inc)
                        val lon = ((raan + anomaly) % 360.0) - 180.0
                        nodes.add(OrbitalObject(name = name, latitude = lat, longitude = lon, altitude = 550.0))
                    }
                }

                if (latestEpoch > 0) {
                    shadowMesh.getOrNull()?.syncWithAtomicClock(latestEpoch)
                }

                if (nodes.isNotEmpty()) {
                    calculateMeshMetrics(nodes, nodes.size, laserActive = true, rttMs = rttMs)
                    globalKnowledge.updateWorldMeshStatus("Mesh Active [CelesTrak: ${nodes.size}]")
                    true
                } else {
                    false
                }
            }
        } catch (e: Exception) {
            Timber.w("CelesTrak orbital telemetry unavailable (${e.javaClass.simpleName}: ${e.message})")
            false
        }
    }

    private fun parseTleEpoch(epoch: String): Long {
        return try {
            val cleanEpoch = epoch.substringBefore(".").substringBefore("Z")
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            sdf.parse(cleanEpoch)?.time ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private fun calculateMeshMetrics(nodes: List<OrbitalObject>, totalKnownSats: Int, laserActive: Boolean, rttMs: Int) {
        val minLat = nodes.minOf { it.latitude }
        val maxLat = nodes.maxOf { it.latitude }
        val minLon = nodes.minOf { it.longitude }
        val maxLon = nodes.maxOf { it.longitude }
        val avgAlt = nodes.map { it.altitude }.average()

        val apertureKm = calculateDistanceSimple(minLat, minLon, maxLat, maxLon, avgAlt)
        val latestNode = nodes.lastOrNull()
        val coordsStr = latestNode?.let {
            "${"%.2f".format(it.latitude)}°, ${"%.2f".format(it.longitude)}° • ${it.altitude.toInt()} km"
        } ?: "N/A"

        globalKnowledge.updateStarlinkMesh(
            globalKnowledge.starlinkMesh.value.copy(
                activeNodes = totalKnownSats,
                signalCoherence = (totalKnownSats.toFloat() / 6500f).coerceIn(0.15f, 1.0f),
                virtualApertureKm = apertureKm,
                laserLinkActive = laserActive,
                networkLatencyMs = rttMs,
                currentCoordinates = coordsStr,
                lastSatelliteName = latestNode?.name ?: "STARLINK"
            )
        )

        if (apertureKm > 12000.0) {
            scope.launch {
                xilonProf.recordDiscovery("ATOMIC_ALIGNMENT", "Global Sync verified via Starlink Constellation.", 5)
            }
        }
    }

    private fun calculateDistanceSimple(lat1: Double, lon1: Double, lat2: Double, lon2: Double, alt: Double): Double {
        val r = 6371.0 + alt
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }
}
