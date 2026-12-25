package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.utils.XilonProfManager
import com.google.gson.Gson
import com.google.gson.JsonObject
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
import javax.inject.Inject
import javax.inject.Singleton

data class MarsRoverPhotoRecord(
    val roverName: String,
    val imgUrl: String,
    val sol: Int,
    val earthDate: String,
    val title: String = "",
    val hash: String = ""
)

/**
 * MARS ROVER SERVICE v2.0 (MULTI-PHOTO REAL NASA SYNC).
 * Fetches real batches of Curiosity & Perseverance photos from NASA Mars Photos API
 * and keyless NASA Images API (rotating pages so every sync loads fresh real imagery).
 */
@Singleton
class MarsRoverService @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService,
    private val blockchainNotary: BlockchainNotaryService,
    private val xilonProf: XilonProfManager,
    private val keyVault: SovereignKeyVault
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient()
    private val gson = Gson()
    private val rovers = listOf("perseverance", "curiosity")
    private var syncJob: Job? = null
    private var nasaLibraryPage = 1

    private val _photos = MutableStateFlow<List<MarsRoverPhotoRecord>>(emptyList())
    val photos: StateFlow<List<MarsRoverPhotoRecord>> = _photos.asStateFlow()

    fun startSyncing() {
        if (syncJob?.isActive == true) return
        syncJob = scope.launch {
            Timber.d("MarsRover: Starting real NASA telemetry sync loop.")
            while (isActive) {
                try {
                    syncNow()
                } catch (e: Exception) {
                    Timber.e(e, "Martian Link failure")
                }
                delay(21_600_000L) // Sync every 6 hours
            }
        }
    }

    suspend fun syncNow(): Int = withContext(Dispatchers.IO) {
        val collected = mutableListOf<MarsRoverPhotoRecord>()
        for (rover in rovers) {
            val batch = fetchMarsIntel(rover)
            collected.addAll(batch)
        }
        if (collected.isNotEmpty()) {
            val merged = (collected + _photos.value)
                .distinctBy { it.imgUrl }
                .take(30)
            _photos.value = merged
            nasaLibraryPage = (nasaLibraryPage % 10) + 1
        }
        collected.size
    }

    private suspend fun fetchMarsIntel(roverName: String): List<MarsRoverPhotoRecord> {
        val apiKey = keyVault.getKey("NASA").ifBlank { "DEMO_KEY" }
        val url = "https://api.nasa.gov/mars-photos/api/v1/rovers/$roverName/latest_photos?api_key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "OmniSovereignLab/2.1")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    val json = gson.fromJson(body, JsonObject::class.java)
                    val photosArray = json?.getAsJsonArray("latest_photos")

                    if (photosArray != null && photosArray.size() > 0) {
                        val batch = mutableListOf<MarsRoverPhotoRecord>()
                        val limit = minOf(photosArray.size(), 8)
                        for (i in 0 until limit) {
                            val item = photosArray.get(i).asJsonObject
                            val imgUrl = item.get("img_src")?.asString?.replace("http://", "https://") ?: continue
                            val actualRover = item.getAsJsonObject("rover")?.get("name")?.asString ?: roverName
                            val sol = item.get("sol")?.asInt ?: 0
                            val earthDate = item.get("earth_date")?.asString ?: ""
                            val camera = item.getAsJsonObject("camera")?.get("full_name")?.asString ?: ""
                            val hash = blockchainNotary.notarizeDiscovery("MARS_ROVER", "ROVER:$actualRover|SOL:$sol|IMG:$imgUrl")

                            batch.add(
                                MarsRoverPhotoRecord(
                                    roverName = actualRover,
                                    imgUrl = imgUrl,
                                    sol = sol,
                                    earthDate = earthDate,
                                    title = camera,
                                    hash = hash
                                )
                            )
                        }
                        if (batch.isNotEmpty()) {
                            val first = batch.first()
                            globalKnowledge.logEvent(
                                "MARS_ROVER",
                                "NASA ${first.roverName}: ${batch.size} imagini reale (Sol ${first.sol}, ${first.earthDate})",
                                4
                            )
                            xilonProf.recordDiscovery(
                                module = "MARTIAN_VISION",
                                content = "Synced ${batch.size} real photos from ${first.roverName} on Sol ${first.sol} (${first.earthDate}).",
                                importance = 4
                            )
                            return batch
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Timber.w(e, "MarsRover: Mars Photos API skipped for $roverName, using keyless NASA Images API")
        }

        return fetchMarsViaKeylessNasaLibrary(roverName)
    }

    private suspend fun fetchMarsViaKeylessNasaLibrary(roverName: String): List<MarsRoverPhotoRecord> {
        val batch = mutableListOf<MarsRoverPhotoRecord>()
        try {
            val url = "https://images-api.nasa.gov/search?q=mars+rover+$roverName&media_type=image&page=$nasaLibraryPage&page_size=8"
            client.newCall(Request.Builder().url(url).header("User-Agent", "OmniSovereignLab/2.1").build()).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                val json = gson.fromJson(body, JsonObject::class.java)
                val items = json?.getAsJsonObject("collection")?.getAsJsonArray("items") ?: return emptyList()

                for (i in 0 until items.size()) {
                    val item = items.get(i).asJsonObject
                    val data = item.getAsJsonArray("data")?.get(0)?.asJsonObject ?: continue
                    val links = item.getAsJsonArray("links") ?: continue
                    val imgUrl = links.get(0)?.asJsonObject?.get("href")?.asString?.replace("http://", "https://") ?: continue
                    val title = data.get("title")?.asString ?: "Mars $roverName"
                    val date = data.get("date_created")?.asString?.take(10) ?: ""
                    val nasaId = data.get("nasa_id")?.asString ?: "nasa_${roverName}_$i"
                    val roverLabel = roverName.replaceFirstChar { it.uppercase() }

                    batch.add(
                        MarsRoverPhotoRecord(
                            roverName = roverLabel,
                            imgUrl = imgUrl,
                            sol = 0,
                            earthDate = date,
                            title = title,
                            hash = nasaId
                        )
                    )
                }
                if (batch.isNotEmpty()) {
                    globalKnowledge.logEvent(
                        "MARS_ROVER",
                        "NASA Images Library ($roverName p.$nasaLibraryPage): ${batch.size} fotografii reale",
                        3
                    )
                }
            }
        } catch (e: Exception) {
            Timber.w(e, "MarsRover keyless NASA library error")
        }
        return batch
    }
}
