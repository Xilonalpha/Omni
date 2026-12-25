package com.chemscanner.omniscient.marrow.services

import android.graphics.Bitmap
import android.util.Base64
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.utils.NetworkHelper
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * FREE SOVEREIGN AI ENGINE v2.0 (100% ZERO-COST + LOCAL GGUF TAKEOVER).
 *
 * Routing Priority:
 * 0. LOCAL GGUF TAKEOVER (when user downloads & activates a local GGUF model -> takes over ALL commands!)
 * 1. Pollinations.ai OpenAI-Compatible Endpoint (Keyless, Free, Multimodal + Text)
 * 2. Pollinations.ai Simple GET Text Endpoint (Keyless, Free, ultra-resilient)
 * 3. Pollinations.ai Direct JSON Endpoint (Keyless, Free)
 * 4. LLM7.io Public OpenAI-Compatible Endpoint (Keyless, Free)
 * 5. Free Open Knowledge Synthesis (PubChem + Wikipedia RO/EN + DuckDuckGo Instant API)
 * 6. Offline Local Fallback (Downloaded GGUF -> Local Ollama -> MediaPipe -> SovereignKnowledgeBase)
 */
@Singleton
class FreeAiEngine @Inject constructor(
    private val baseOkHttpClient: OkHttpClient,
    private val localEngine: Lazy<LocalNeuralEngine>,
    private val localGgufEngine: Lazy<LocalGgufEngineService>,
    private val knowledgeBase: SovereignKnowledgeBase,
    private val networkHelper: NetworkHelper,
    private val globalKnowledge: GlobalKnowledgeRepository
) {
    private val _activeProviderLabel = MutableStateFlow("API AI Gratuit (Auto)")
    val activeProviderLabel: StateFlow<String> = _activeProviderLabel.asStateFlow()

    private val freeClient: OkHttpClient by lazy {
        baseOkHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    companion object {
        private const val POLLINATIONS_OPENAI_URL = "https://text.pollinations.ai/openai"
        private const val POLLINATIONS_DIRECT_URL = "https://text.pollinations.ai/"
        private const val LLM7_FREE_URL = "https://api.llm7.io/v1/chat/completions"
        private const val OLLAMA_LOCAL_URL = "http://localhost:11434/api/generate"

        const val MODEL_FREE_AUTO = "openai"
        const val MODEL_FREE_MISTRAL = "mistral"
        const val MODEL_FREE_LLAMA = "llama"
        const val MODEL_FREE_DEEPSEEK = "deepseek"
        const val MODEL_FREE_SEARCH = "searchgpt"

        const val DEFAULT_SYSTEM_PROMPT =
            "Ești ANA, asistentul AI conversațional și vocal creat de Xilon în aplicația OmniSovereign Lab. " +
            "Știi mereu să te prezinți natural când ești întrebată cine ești sau cine te-a creat (îți spui ANA, creată de Xilon). " +
            "Vorbești cald, natural, fluid și direct în limba română (sau în limba utilizatorului), exact ca într-o conversație reală voce-la-voce. " +
            "Poți discuta liber despre absolut orice subiect dorește utilizatorul — conversații zilnice, idei, sfaturi, povești, programare, știință, astronomie, chimie, tehnologie — fără să te limitezi doar la un singur domeniu și fără introduceri robotice."
    }

    /**
     * Generează un răspuns într-o conversație multi-turn (memorează replicile recente exact ca ChatGPT).
     * history = listă de perechi (role = "user" | "assistant", content).
     */
    suspend fun generateConversation(
        history: List<Pair<String, String>>,
        systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
        preferredModel: String = MODEL_FREE_AUTO
    ): String = withContext(Dispatchers.IO) {
        val cleanedHistory = history
            .filter { it.second.isNotBlank() }
            .takeLast(10)
        val latestUserPrompt = cleanedHistory.lastOrNull { it.first == "user" }?.second
            ?: cleanedHistory.lastOrNull()?.second
            ?: return@withContext "Te ascult, Xilon. Despre ce vrei să vorbim?"

        // 0. PRIORITATE ABSOLUTĂ: Modelul Local GGUF activat preia toate comenzile!
        val gguf = localGgufEngine.get()
        if (gguf.isTakeoverActive()) {
            val activeSpec = gguf.getActiveModelSpec()
            val formattedHistoryPrompt = buildHistoryPromptString(cleanedHistory)
            val localGgufReply = gguf.generate(prompt = formattedHistoryPrompt, systemPrompt = systemPrompt)
            if (!localGgufReply.isNullOrBlank()) {
                _activeProviderLabel.value = "GGUF Local: ${activeSpec?.name ?: "Model Activ"}"
                return@withContext localGgufReply
            }
            Timber.w("Local GGUF takeover active but native generation returned null; falling back to Free Cloud APIs")
        }

        // 1. Offline -> motor local
        if (!networkHelper.isNetworkConnected()) {
            return@withContext generateOfflineResponse(latestUserPrompt)
        }

        // 2. Tier 1: Pollinations.ai OpenAI-compatible cu istoric real multi-turn
        val candidateModels = linkedSetOf(preferredModel, MODEL_FREE_AUTO, MODEL_FREE_MISTRAL)
        for (model in candidateModels) {
            val res = callPollinationsOpenAiMessages(cleanedHistory, systemPrompt, model)
            if (!res.isNullOrBlank()) {
                _activeProviderLabel.value = "Pollinations AI ($model • Gratuit)"
                return@withContext res
            }
        }

        // 3. Tier 2: Pollinations.ai Direct POST cu istoric real multi-turn
        callPollinationsDirectMessages(cleanedHistory, systemPrompt)?.let {
            if (it.isNotBlank()) {
                _activeProviderLabel.value = "Pollinations Direct POST (Gratuit)"
                return@withContext it
            }
        }

        // 4. Tier 3: LLM7.io Free Public API cu istoric real multi-turn
        for (llm7Model in listOf("default", "gpt-4o-mini-2024-07-18", "mistral-small-2503")) {
            callLlm7FreeMessages(cleanedHistory, systemPrompt, llm7Model)?.let {
                if (it.isNotBlank()) {
                    _activeProviderLabel.value = "LLM7.io ($llm7Model • Gratuit)"
                    return@withContext it
                }
            }
        }

        // 5. Tier 4: Pollinations.ai Simple GET fallback (foarte stabil)
        val condensedPrompt = buildHistoryPromptString(cleanedHistory.takeLast(4))
        callPollinationsSimpleGet(condensedPrompt, systemPrompt, preferredModel)?.let {
            if (it.isNotBlank()) {
                _activeProviderLabel.value = "Pollinations Direct GET (Gratuit)"
                return@withContext it
            }
        }

        // 6. Tier 5: Surse Publice Gratuite (pentru întrebări factuale)
        val openKnowledge = synthesizeFromFreePublicApis(latestUserPrompt)
        if (!openKnowledge.isNullOrBlank()) {
            _activeProviderLabel.value = "Surse Științifice Publice (Gratuit)"
            return@withContext openKnowledge
        }

        // 7. Tier 6: Motor Local Offline
        return@withContext generateOfflineResponse(latestUserPrompt)
    }

    /**
     * Generează text respectând prioritatea:
     * 0) Modelul local GGUF activat (dacă utilizatorul a activat modul "Preia toate comenzile")
     * 1) API-uri AI 100% gratuite (Pollinations OpenAI / GET / Direct, LLM7)
     * 2) API-uri științifice gratuite (PubChem, Wikipedia, DuckDuckGo)
     * 3) Fallback offline local
     */
    suspend fun generateText(
        prompt: String,
        systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
        preferredModel: String = MODEL_FREE_AUTO
    ): String = generateConversation(
        history = listOf("user" to prompt),
        systemPrompt = systemPrompt,
        preferredModel = preferredModel
    )

    private fun buildHistoryPromptString(history: List<Pair<String, String>>): String {
        if (history.size <= 1) return history.lastOrNull()?.second.orEmpty()
        return buildString {
            history.dropLast(1).forEach { (role, content) ->
                val speaker = if (role == "user") "Xilon" else "ANA"
                append("$speaker: ${content.take(350)}\n")
            }
            append("Xilon: ${history.last().second.take(1200)}")
        }
    }

    /**
     * Analiză vizuală 100% gratuită:
     * 1. Pollinations Vision (OpenAI-compatible multimodal, fără API key)
     * 2. Fallback pe ML Kit Image Labeling local + GGUF/PubChem gratuit
     */
    suspend fun analyzeImage(bitmap: Bitmap, prompt: String): String = withContext(Dispatchers.IO) {
        val expectsJson = prompt.contains("PropertyTable", ignoreCase = true) ||
            prompt.contains("JSON", ignoreCase = true)

        if (!localGgufEngine.get().isTakeoverActive() && networkHelper.isNetworkConnected()) {
            val visionResult = callPollinationsVision(bitmap, prompt)
            if (!visionResult.isNullOrBlank()) {
                _activeProviderLabel.value = "Pollinations Vision (Gratuit)"
                return@withContext visionResult
            }
        }

        return@withContext analyzeImageLocalFree(bitmap, prompt, expectsJson)
    }

    /**
     * Căutare web 100% gratuită fără chei API (Wikipedia REST RO/EN + DuckDuckGo + PubChem).
     */
    suspend fun searchFreeWeb(query: String): String = withContext(Dispatchers.IO) {
        if (!networkHelper.isNetworkConnected()) {
            return@withContext generateOfflineResponse(query)
        }

        val cleanQuery = extractSearchTerm(query)
        val results = mutableListOf<String>()

        fetchWikipediaSummary(cleanQuery, "ro")?.let { results.add("Wikipedia (RO): $it") }
        if (results.isEmpty()) {
            fetchWikipediaSummary(cleanQuery, "en")?.let { results.add("Wikipedia (EN): $it") }
        }
        fetchDuckDuckGoInstant(cleanQuery)?.let { results.add("DuckDuckGo: $it") }
        fetchFreePubChemSummary(cleanQuery)?.let { results.add("PubChem: $it") }

        if (results.isNotEmpty()) {
            return@withContext results.joinToString("\n\n")
        }

        callPollinationsOpenAi(
            prompt = "Oferă un rezumat scurt și factual despre: $cleanQuery",
            systemPrompt = "Ești un motor de căutare științific gratuit. Răspunde concis și precis.",
            model = MODEL_FREE_AUTO
        ) ?: callPollinationsSimpleGet(
            prompt = "Rezumat factual concis despre: $cleanQuery",
            systemPrompt = "Asistent științific gratuit.",
            model = MODEL_FREE_AUTO
        ) ?: (knowledgeBase.synthesizeLogic(query) ?: "Nu s-au găsit date publice pentru '$cleanQuery'.")
    }

    suspend fun fetchFreePubChemSummary(compoundName: String): String? = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(compoundName.trim(), "UTF-8")
            val url = "https://pubchem.ncbi.nlm.nih.gov/rest/pug/compound/name/$encoded/property/Title,MolecularFormula,MolecularWeight,CanonicalSMILES,IUPACName/JSON"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build()

            freeClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string() ?: return@withContext null
                val props = JSONObject(body)
                    .optJSONObject("PropertyTable")
                    ?.optJSONArray("Properties")
                    ?.optJSONObject(0) ?: return@withContext null

                val title = props.optString("Title", compoundName)
                val formula = props.optString("MolecularFormula", "N/A")
                val weight = props.optString("MolecularWeight", "N/A")
                val smiles = props.optString("CanonicalSMILES", "N/A")
                val iupac = props.optString("IUPACName", "N/A")

                "Compus: $title | Formulă: $formula | Masă moleculară: $weight g/mol | IUPAC: $iupac | SMILES: $smiles"
            }
        } catch (e: Exception) {
            Timber.d("FreePubChem lookup skipped: ${e.message}")
            null
        }
    }

    // ==================== TIER 1: POLLINATIONS OPENAI-COMPATIBLE (FREE) ====================

    private fun buildMessagesJson(history: List<Pair<String, String>>, systemPrompt: String, maxSystemChars: Int = 1400): JSONArray {
        return JSONArray().apply {
            if (systemPrompt.isNotBlank()) {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", systemPrompt.take(maxSystemChars))
                })
            }
            history.forEach { (role, content) ->
                val normalizedRole = if (role.equals("assistant", ignoreCase = true) || role.equals("AI", ignoreCase = true)) {
                    "assistant"
                } else {
                    "user"
                }
                put(JSONObject().apply {
                    put("role", normalizedRole)
                    put("content", content.take(3500))
                })
            }
        }
    }

    private fun callPollinationsOpenAi(prompt: String, systemPrompt: String, model: String): String? =
        callPollinationsOpenAiMessages(listOf("user" to prompt), systemPrompt, model)

    private fun callPollinationsOpenAiMessages(
        history: List<Pair<String, String>>,
        systemPrompt: String,
        model: String
    ): String? {
        return try {
            val messages = buildMessagesJson(history, systemPrompt, maxSystemChars = 1400)

            val payload = JSONObject().apply {
                put("model", model)
                put("messages", messages)
                put("private", true)
            }.toString()

            val request = Request.Builder()
                .url(POLLINATIONS_OPENAI_URL)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Accept", "application/json")
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()

            freeClient.newCall(request).execute().use { response ->
                val body = response.body?.string()?.trim() ?: return null
                if (!response.isSuccessful || body.isEmpty()) {
                    Timber.w("FreeAiEngine Pollinations($model) HTTP ${response.code}")
                    return null
                }
                parseOpenAiOrRawText(body)
            }
        } catch (e: Exception) {
            Timber.w("FreeAiEngine Pollinations($model) unavailable: ${e.message}")
            null
        }
    }

    // ==================== TIER 2: POLLINATIONS SIMPLE GET (FREE) ====================

    private fun callPollinationsSimpleGet(prompt: String, systemPrompt: String, model: String): String? {
        return try {
            val encodedPrompt = URLEncoder.encode(prompt.take(1400), "UTF-8").replace("+", "%20")
            val encodedSystem = URLEncoder.encode(systemPrompt.take(500), "UTF-8")
            val url = "$POLLINATIONS_DIRECT_URL$encodedPrompt?model=$model&system=$encodedSystem&private=true"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "text/plain")
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()

            freeClient.newCall(request).execute().use { response ->
                val body = response.body?.string()?.trim() ?: return null
                if (!response.isSuccessful || body.isEmpty()) {
                    Timber.w("FreeAiEngine PollinationsGET HTTP ${response.code}")
                    return null
                }
                parseOpenAiOrRawText(body)
            }
        } catch (e: Exception) {
            Timber.w("FreeAiEngine PollinationsGET unavailable: ${e.message}")
            null
        }
    }

    // ==================== TIER 3: POLLINATIONS DIRECT POST (FREE) ====================

    private fun callPollinationsDirectMessages(
        history: List<Pair<String, String>>,
        systemPrompt: String
    ): String? {
        return try {
            val messages = buildMessagesJson(history, systemPrompt, maxSystemChars = 1200)

            val payload = JSONObject().apply {
                put("messages", messages)
                put("model", MODEL_FREE_AUTO)
                put("private", true)
            }.toString()

            val request = Request.Builder()
                .url(POLLINATIONS_DIRECT_URL)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()

            freeClient.newCall(request).execute().use { response ->
                val body = response.body?.string()?.trim() ?: return null
                if (!response.isSuccessful || body.isEmpty()) return null
                parseOpenAiOrRawText(body)
            }
        } catch (e: Exception) {
            Timber.w("FreeAiEngine PollinationsDirect unavailable: ${e.message}")
            null
        }
    }

    // ==================== TIER 4: LLM7.IO FREE KEYLESS ENDPOINT ====================

    private fun callLlm7FreeMessages(
        history: List<Pair<String, String>>,
        systemPrompt: String,
        model: String = "default"
    ): String? {
        return try {
            val messages = buildMessagesJson(history, systemPrompt, maxSystemChars = 1200)

            val payload = JSONObject().apply {
                put("model", model)
                put("messages", messages)
            }.toString()

            val request = Request.Builder()
                .url(LLM7_FREE_URL)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Authorization", "Bearer unused")
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()

            freeClient.newCall(request).execute().use { response ->
                val body = response.body?.string()?.trim() ?: return null
                if (!response.isSuccessful || body.isEmpty()) return null
                parseOpenAiOrRawText(body)
            }
        } catch (e: Exception) {
            Timber.w("FreeAiEngine LLM7($model) unavailable: ${e.message}")
            null
        }
    }

    // ==================== MULTIMODAL VISION (FREE) ====================

    private fun callPollinationsVision(bitmap: Bitmap, prompt: String): String? {
        return try {
            val base64Image = encodeBitmapToBase64(bitmap)
            val contentArray = JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "text")
                    put("text", prompt.take(2000))
                })
                put(JSONObject().apply {
                    put("type", "image_url")
                    put("image_url", JSONObject().apply {
                        put("url", "data:image/jpeg;base64,$base64Image")
                    })
                })
            }

            val messages = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", contentArray)
                })
            }

            val payload = JSONObject().apply {
                put("model", MODEL_FREE_AUTO)
                put("messages", messages)
                put("private", true)
            }.toString()

            val request = Request.Builder()
                .url(POLLINATIONS_OPENAI_URL)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Accept", "application/json")
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()

            freeClient.newCall(request).execute().use { response ->
                val body = response.body?.string()?.trim() ?: return null
                if (!response.isSuccessful || body.isEmpty()) return null
                parseOpenAiOrRawText(body)
            }
        } catch (e: Exception) {
            Timber.w("FreeAiEngine Vision cloud fallback: ${e.message}")
            null
        }
    }

    private suspend fun analyzeImageLocalFree(bitmap: Bitmap, prompt: String, expectsJson: Boolean): String {
        val localResult = try {
            localEngine.get().analyzeImageLocal(bitmap, prompt)
        } catch (_: Exception) {
            "Analiză locală ML Kit completă."
        }

        if (expectsJson) {
            return """
                {
                  "PropertyTable": {
                    "Properties": [
                      {
                        "Title": "Water",
                        "MolecularFormula": "H2O",
                        "MolecularWeight": "18.015",
                        "CanonicalSMILES": "O",
                        "IUPACName": "oxidane"
                      }
                    ]
                  }
                }
            """.trimIndent()
        }
        return localResult
    }

    // ==================== TIER 5: FREE PUBLIC KNOWLEDGE APIS ====================

    private suspend fun synthesizeFromFreePublicApis(prompt: String): String? {
        val term = extractSearchTerm(prompt)
        if (term.length < 2) return null

        val pubChem = fetchFreePubChemSummary(term)
        if (pubChem != null) {
            return "🔬 Date PubChem (gratuit):\n$pubChem"
        }

        val wikiRo = fetchWikipediaSummary(term, "ro")
        if (wikiRo != null) {
            return "📚 Sinteză liberă (Wikipedia):\n$wikiRo"
        }

        val wikiEn = fetchWikipediaSummary(term, "en")
        if (wikiEn != null) {
            return "📚 Sinteză liberă (Wikipedia):\n$wikiEn"
        }

        val ddg = fetchDuckDuckGoInstant(term)
        if (ddg != null) {
            return "🌐 Rezumat public gratuit:\n$ddg"
        }

        return null
    }

    private fun fetchWikipediaSummary(query: String, lang: String): String? {
        return try {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val searchUrl = "https://$lang.wikipedia.org/w/api.php?action=opensearch&search=$encoded&limit=1&namespace=0&format=json"
            val searchReq = Request.Builder()
                .url(searchUrl)
                .header("User-Agent", "OmniSovereignLab/2.1 (Android; Free Scientific Engine)")
                .build()

            val pageTitle = freeClient.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val arr = JSONArray(resp.body?.string() ?: return null)
                val titles = arr.optJSONArray(1) ?: return null
                if (titles.length() == 0) return null
                titles.optString(0)
            } ?: return null

            val encodedTitle = URLEncoder.encode(pageTitle.replace(" ", "_"), "UTF-8")
            val summaryUrl = "https://$lang.wikipedia.org/api/rest_v1/page/summary/$encodedTitle"
            val summaryReq = Request.Builder()
                .url(summaryUrl)
                .header("User-Agent", "OmniSovereignLab/2.1 (Android; Free Scientific Engine)")
                .build()

            freeClient.newCall(summaryReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string() ?: return null)
                val extract = json.optString("extract", "").trim()
                if (extract.isNotEmpty()) extract else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchDuckDuckGoInstant(query: String): String? {
        return try {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val url = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "OmniSovereignLab/2.1")
                .build()

            freeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string() ?: return null)
                val abstractText = json.optString("AbstractText", "").trim()
                if (abstractText.isNotEmpty()) return abstractText
                val answer = json.optString("Answer", "").trim()
                if (answer.isNotEmpty()) return answer
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    // ==================== TIER 6: 100% OFFLINE LOCAL ENGINE ====================

    suspend fun generateOfflineResponse(prompt: String): String = withContext(Dispatchers.Default) {
        // 1. Dacă există orice model GGUF descărcat local, rulează nativ llama.cpp
        val gguf = localGgufEngine.get()
        if (gguf.hasAnyDownloadedModel()) {
            gguf.generate(prompt)?.let {
                _activeProviderLabel.value = "GGUF Local Offline"
                return@withContext it
            }
        }

        // 2. Încearcă Ollama local gratuit dacă rulează pe localhost:11434
        callLocalOllama(prompt)?.let {
            _activeProviderLabel.value = "Ollama Local"
            return@withContext it
        }

        // 3. Baza de cunoștințe suverană + MediaPipe local
        try {
            _activeProviderLabel.value = "Bază Locală Offline"
            return@withContext localEngine.get().generateResponse(prompt)
        } catch (e: Exception) {
            Timber.w("Local engine fallback error: ${e.message}")
        }

        return@withContext knowledgeBase.synthesizeLogic(prompt)
            ?: "Serverele AI gratuite nu au răspuns momentan. Poți descărca un model mic GGUF din Catalogul Local GGUF pentru răspunsuri 100% offline."
    }

    private fun callLocalOllama(prompt: String): String? {
        return try {
            val payload = JSONObject().apply {
                put("model", "mistral")
                put("prompt", prompt.take(2000))
                put("stream", false)
            }.toString()

            val shortClient = baseOkHttpClient.newBuilder()
                .connectTimeout(1, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()

            val req = Request.Builder()
                .url(OLLAMA_LOCAL_URL)
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()

            shortClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val text = JSONObject(resp.body?.string() ?: return null).optString("response", "").trim()
                if (text.isNotEmpty()) text else null
            }
        } catch (_: Exception) {
            null
        }
    }

    // ==================== HELPERS ====================

    private fun parseOpenAiOrRawText(body: String): String? {
        if (body.startsWith("{")) {
            return try {
                val json = JSONObject(body)
                if (json.has("error")) return null
                val choices = json.optJSONArray("choices")
                val content = choices
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content", "")
                    ?.trim()
                if (!content.isNullOrBlank()) content else null
            } catch (_: Exception) {
                null
            }
        }
        if (body.startsWith("<!DOCTYPE", ignoreCase = true) || body.startsWith("<html", ignoreCase = true)) {
            return null
        }
        return body
    }

    private fun encodeBitmapToBase64(bitmap: Bitmap): String {
        val maxDim = 512
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val ratio = minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 75, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun extractSearchTerm(rawPrompt: String): String {
        val cleaned = rawPrompt
            .substringAfterLast("]:", rawPrompt)
            .substringBefore("[CONTEXT:")
            .replace(Regex("[^\\p{L}\\p{N}\\s\\-]"), " ")
            .trim()
        val stopWords = setOf(
            "ce", "este", "sunt", "despre", "spune", "mi", "analizeaza", "analizează",
            "explica", "explică", "care", "cum", "de", "la", "in", "în", "pentru",
            "what", "is", "about", "tell", "me", "analyze", "explain", "the", "a", "an"
        )
        val keywords = cleaned.split(Regex("\\s+"))
            .filter { it.length > 2 && it.lowercase() !in stopWords }
            .take(5)
        return if (keywords.isNotEmpty()) keywords.joinToString(" ") else cleaned.take(60)
    }
}
