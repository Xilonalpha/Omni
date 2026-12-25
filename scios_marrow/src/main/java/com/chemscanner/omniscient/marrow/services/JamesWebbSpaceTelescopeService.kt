package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.utils.XilonProfManager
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
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * JWST SPACE SERVICE v3.1 (100% FREE PUBLIC NASA IMAGES API WITH ROTATING OBSERVATIONS).
 * AUTHORITY: ARCHITECT XILON.
 * Rotates through unseen real NASA JWST observations instead of repeating item #0.
 */
@Singleton
class JamesWebbSpaceTelescopeService @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val neuralLattice: XilonNeuralLatticeService,
    private val ttsService: TextToSpeechService,
    private val xilonProf: XilonProfManager,
    private val blockchainNotary: BlockchainNotaryService
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient()
    private val seenNasaIds = LinkedHashSet<String>()
    private var currentPage = 1
    private var syncJob: Job? = null

    fun startDeepSpaceSync() {
        if (syncJob?.isActive == true) return
        syncJob = scope.launch {
            globalKnowledge.logEvent("JWST_CORE", "Sincronizare observații publice reale JWST (NASA Images API).", 5)
            while (isActive) {
                try { fetchLatestCosmicData() } catch (e: Exception) { Timber.w(e, "JWST sync skipped") }
                delay(43_200_000L)
            }
        }
    }

    fun stopDeepSpaceSync() {
        syncJob?.cancel()
        syncJob = null
    }

    suspend fun forceImmediateIntercept() = withContext(Dispatchers.IO) {
        globalKnowledge.logEvent("JWST_MANUAL", "Interceptare observație reală JWST din NASA Images API...", 4)
        fetchLatestCosmicData()
    }

    private suspend fun fetchLatestCosmicData() {
        // Official NASA Image and Video Library API — 100% free, zero API key required
        val request = Request.Builder()
            .url("https://images-api.nasa.gov/search?q=james+webb+space+telescope&media_type=image&page=$currentPage&page_size=25")
            .header("User-Agent", "OmniSovereignLab/2.1")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return
                val body = response.body?.string() ?: return
                val items = JSONObject(body)
                    .optJSONObject("collection")
                    ?.optJSONArray("items") ?: return

                var chosenData: JSONObject? = null
                for (i in 0 until items.length()) {
                    val dataObj = items.optJSONObject(i)
                        ?.optJSONArray("data")
                        ?.optJSONObject(0) ?: continue
                    val nasaId = dataObj.optString("nasa_id", "")
                    if (nasaId.isNotBlank() && nasaId !in seenNasaIds) {
                        seenNasaIds.add(nasaId)
                        chosenData = dataObj
                        break
                    }
                }

                if (chosenData == null && items.length() > 0) {
                    currentPage = (currentPage % 10) + 1
                    chosenData = items.optJSONObject(0)?.optJSONArray("data")?.optJSONObject(0)
                }

                val data = chosenData ?: return
                val title = data.optString("title", "JWST Observation")
                val date = data.optString("date_created", "").take(10)
                val nasaId = data.optString("nasa_id", "")
                val description = data.optString("description", title)
                val analysis = neuralLattice.computeSovereignIntelligence(
                    "Analizează științific în limba română observația reală JWST [$nasaId, $date]: $title — ${description.take(260)}"
                )

                globalKnowledge.logEvent("JWST_CORE", "Observație JWST ($date): $title", 4)
                xilonProf.recordDiscovery("JWST_DEEP_SPACE", "[$nasaId | $date] $title\n$analysis", 5)
                withContext(Dispatchers.Main) { ttsService.speak("Observație JWST recepționată: $title.") }
            }
        } catch (e: Exception) { Timber.w(e, "JWST public feed unreachable") }
    }
}
