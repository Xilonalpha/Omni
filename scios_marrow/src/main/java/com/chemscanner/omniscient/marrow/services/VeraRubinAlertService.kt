package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.CosmicAlert
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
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
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * VERA RUBIN / FINK BROKER ALERT SERVICE (100% REAL PUBLIC ASTRONOMY API).
 * Queries live ZTF/Rubin Fink Broker transient alerts (Microlensing, Supernova, Solar System/Unknown).
 */
@Singleton
class VeraRubinAlertService @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val gateway: OmnipresenceGateway,
    private val ttsService: TextToSpeechService
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
    private val gson = Gson()

    private val finkApiUrl = "https://fink-portal.org/api/v1/latests"

    private var alertJob: Job? = null

    fun startAlertStream() {
        if (alertJob?.isActive == true) return
        alertJob = scope.launch {
            while (isActive) {
                try {
                    fetchNow()
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    Timber.w(e, "Fink stream poll skipped")
                }
                delay(300_000L)
            }
        }
    }

    fun stopAlertStream() {
        alertJob?.cancel()
        alertJob = null
    }

    /**
     * Immediately queries Fink Broker API across live transient classes.
     * Returns total number of alerts processed in this sync.
     */
    suspend fun fetchNow(): Int = withContext(Dispatchers.IO) {
        var totalFetched = 0
        val classes = listOf("Supernova candidate", "Microlensing candidate", "Unknown")
        for (cls in classes) {
            totalFetched += fetchLatestCosmicEvents(cls)
        }
        totalFetched
    }

    private suspend fun fetchLatestCosmicEvents(objectClass: String): Int = withContext(Dispatchers.IO) {
        val encodedClass = URLEncoder.encode(objectClass, "UTF-8")
        val url = "$finkApiUrl?class=$encodedClass&n=5"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "OmniSovereignLab-Android/1.0")
            .get()
            .build()

        var count = 0
        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()?.trim() ?: return@withContext 0
                    if (body.startsWith("<!DOCTYPE") || body.startsWith("<html")) return@withContext 0

                    val jsonElement = try {
                        gson.fromJson(body, JsonElement::class.java)
                    } catch (_: Exception) {
                        null
                    }

                    if (jsonElement is JsonArray) {
                        jsonElement.forEach { element ->
                            if (element.isJsonObject) {
                                processAlert(element.asJsonObject, objectClass)
                                count++
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Timber.v("Fink Link unreachable: ${e.message}")
        }
        count
    }

    private fun processAlert(json: JsonObject, originalClass: String) {
        val objectId = json.get("i:objectId")?.takeIf { !it.isJsonNull }?.asString ?: return
        val type = json.get("v:classification")?.takeIf { !it.isJsonNull }?.asString ?: originalClass
        val ra = json.get("i:ra")?.takeIf { !it.isJsonNull }?.asDouble ?: 0.0
        val dec = json.get("i:dec")?.takeIf { !it.isJsonNull }?.asDouble ?: 0.0
        val mag = json.get("i:magpsf")?.takeIf { !it.isJsonNull }?.asFloat ?: 0.0f
        val conf = json.get("v:probability")?.takeIf { !it.isJsonNull }?.asFloat ?: 0.0f

        val alert = CosmicAlert(
            objectId = objectId,
            type = type,
            ra = ra,
            dec = dec,
            magnitude = mag,
            confidence = conf,
            timestamp = System.currentTimeMillis()
        )

        val history = globalKnowledge.cosmicAlertHistory.value
        if (history.none { it.objectId == objectId }) {
            globalKnowledge.updateCosmicAlert(alert)
            globalKnowledge.logEvent("VERA_RUBIN", "Fink Live: $objectId ($type, mag ${"%.2f".format(mag)})", 4)
            gateway.ingestCosmicAlert(type, "RA:${"%.2f".format(ra)}", mag)
        }
    }
}
