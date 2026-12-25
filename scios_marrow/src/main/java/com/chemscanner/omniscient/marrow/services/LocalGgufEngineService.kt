package com.chemscanner.omniscient.marrow.services

import android.content.Context
import android.os.Build
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.ModelDownloadStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import net.ladenthin.llama.LlamaModel
import net.ladenthin.llama.parameters.ChatRequest
import net.ladenthin.llama.parameters.ModelParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class GgufModelSpec(
    val id: String,
    val name: String,
    val family: String,
    val parameters: String,
    val quantization: String,
    val approxSizeMb: Int,
    val fileName: String,
    val downloadUrl: String,
    val descriptionRo: String,
    val recommendedRamGb: Int
)

data class GgufModelDownloadState(
    val modelId: String,
    val isDownloading: Boolean = false,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedMbPerSec: Float = 0f,
    val error: String? = null
)

data class GgufRuntimeState(
    val catalog: List<GgufModelSpec> = emptyList(),
    val downloadedIds: Set<String> = emptySet(),
    val downloadedSizesMb: Map<String, Long> = emptyMap(),
    val activeModelId: String? = null,
    val isTakeoverEnabled: Boolean = false,
    val isModelLoadedInRam: Boolean = false,
    val isLoadingModel: Boolean = false,
    val downloadStates: Map<String, GgufModelDownloadState> = emptyMap(),
    val lastTokensPerSec: Float = 0f,
    val statusMessage: String = "Niciun model local GGUF activat (se folosesc API-urile gratuite)."
)

/**
 * LOCAL GGUF MODEL CATALOG & NATIVE LLAMA.CPP ENGINE.
 *
 * - Downloads real open-weight quantized GGUF models from HuggingFace directly to app internal storage.
 * - Validates the GGUF binary magic header ("GGUF") before accepting a download.
 * - Executes models natively on-device via llama.cpp (net.ladenthin:llama-android)
 *   with UTF-8-safe JNI serialization, chat templates, and repetition penalties.
 * - When Takeover Mode is enabled with an active downloaded GGUF model, ALL AI commands
 *   across the entire app are intercepted and executed locally by this engine.
 */
@Singleton
class LocalGgufEngineService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val baseOkHttpClient: OkHttpClient,
    private val globalKnowledge: GlobalKnowledgeRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val modelMutex = Mutex()
    private val prefs = context.getSharedPreferences("sovereign_gguf_prefs", Context.MODE_PRIVATE)
    private val modelsDir: File by lazy {
        File(context.filesDir, "gguf_models").apply { if (!exists()) mkdirs() }
    }

    private val downloadClient: OkHttpClient by lazy {
        baseOkHttpClient.newBuilder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private var loadedModel: LlamaModel? = null
    private var loadedModelId: String? = null
    private val activeDownloadJobs = mutableMapOf<String, Job>()

    companion object {
        private const val KEY_ACTIVE_MODEL_ID = "active_gguf_model_id"
        private const val KEY_TAKEOVER_ENABLED = "gguf_takeover_enabled"
        private const val MIN_VALID_GGUF_BYTES = 10L * 1024L * 1024L // 10 MB minimum for real weights

        val CATALOG: List<GgufModelSpec> = listOf(
            GgufModelSpec(
                id = "smollm2_135m",
                name = "SmolLM2 135M Instruct",
                family = "HuggingFaceTB",
                parameters = "135M",
                quantization = "Q4_K_M",
                approxSizeMb = 105,
                fileName = "SmolLM2-135M-Instruct-Q4_K_M.gguf",
                downloadUrl = "https://huggingface.co/bartowski/SmolLM2-135M-Instruct-GGUF/resolve/main/SmolLM2-135M-Instruct-Q4_K_M.gguf",
                descriptionRo = "Cel mai mic și rapid model GGUF (~105 MB). Ideal pentru telefoane cu memorie limitată și răspuns instant offline.",
                recommendedRamGb = 2
            ),
            GgufModelSpec(
                id = "smollm2_360m",
                name = "SmolLM2 360M Instruct",
                family = "HuggingFaceTB",
                parameters = "360M",
                quantization = "Q4_K_M",
                approxSizeMb = 271,
                fileName = "SmolLM2-360M-Instruct-Q4_K_M.gguf",
                downloadUrl = "https://huggingface.co/bartowski/SmolLM2-360M-Instruct-GGUF/resolve/main/SmolLM2-360M-Instruct-Q4_K_M.gguf",
                descriptionRo = "Echilibru excelent între dimensiune (~271 MB) și coerență. Antrenat pe 4 trilioane de tokeni.",
                recommendedRamGb = 3
            ),
            GgufModelSpec(
                id = "qwen25_05b",
                name = "Qwen 2.5 0.5B Instruct",
                family = "Alibaba Qwen",
                parameters = "0.5B",
                quantization = "Q4_K_M",
                approxSizeMb = 491,
                fileName = "qwen2.5-0.5b-instruct-q4_k_m.gguf",
                downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf",
                descriptionRo = "Recomandat pentru limba română, știință, chimie și raționament rapid (~491 MB).",
                recommendedRamGb = 4
            ),
            GgufModelSpec(
                id = "tinyllama_1b",
                name = "TinyLlama 1.1B Chat",
                family = "TinyLlama",
                parameters = "1.1B",
                quantization = "Q4_K_M",
                approxSizeMb = 669,
                fileName = "tinyllama-1.1b-chat-v1.0.Q4_K_M.gguf",
                downloadUrl = "https://huggingface.co/TheBloke/TinyLlama-1.1B-Chat-v1.0-GGUF/resolve/main/tinyllama-1.1b-chat-v1.0.Q4_K_M.gguf",
                descriptionRo = "Model clasic conversațional 1.1B, foarte stabil pe procesoare ARM64 (~669 MB).",
                recommendedRamGb = 4
            ),
            GgufModelSpec(
                id = "llama32_1b",
                name = "Llama 3.2 1B Instruct",
                family = "Meta Llama",
                parameters = "1.2B",
                quantization = "Q4_K_M",
                approxSizeMb = 808,
                fileName = "Llama-3.2-1B-Instruct-Q4_K_M.gguf",
                downloadUrl = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf",
                descriptionRo = "Cel mai avansat model compact din catalog (~808 MB), excelent pentru analize complexe complet offline.",
                recommendedRamGb = 6
            )
        )
    }

    private val _state = MutableStateFlow(GgufRuntimeState(catalog = CATALOG))
    val state: StateFlow<GgufRuntimeState> = _state.asStateFlow()

    init {
        refreshLocalInventory()
    }

    fun refreshLocalInventory() {
        val downloaded = mutableSetOf<String>()
        val sizes = mutableMapOf<String, Long>()

        for (spec in CATALOG) {
            val file = getModelFile(spec)
            if (isValidGgufFile(file)) {
                downloaded.add(spec.id)
                sizes[spec.id] = file.length() / (1024L * 1024L)
            }
        }

        var savedActive = prefs.getString(KEY_ACTIVE_MODEL_ID, null)
        var savedTakeover = prefs.getBoolean(KEY_TAKEOVER_ENABLED, false)

        if (savedActive != null && savedActive !in downloaded) {
            savedActive = downloaded.firstOrNull()
            if (savedActive == null) savedTakeover = false
            prefs.edit()
                .putString(KEY_ACTIVE_MODEL_ID, savedActive)
                .putBoolean(KEY_TAKEOVER_ENABLED, savedTakeover)
                .apply()
        }

        val activeSpec = CATALOG.find { it.id == savedActive }
        val status = when {
            savedTakeover && activeSpec != null ->
                "PRELUARE ACTIVĂ: ${activeSpec.name} procesează toate comenzile local."
            activeSpec != null ->
                "${activeSpec.name} descărcat. Activează comutatorul pentru a prelua toate comenzile."
            else ->
                "Niciun model local GGUF descărcat. Aplicația folosește API-urile AI gratuite."
        }

        _state.update {
            it.copy(
                downloadedIds = downloaded,
                downloadedSizesMb = sizes,
                activeModelId = savedActive,
                isTakeoverEnabled = savedTakeover && savedActive != null,
                statusMessage = status
            )
        }

        if (savedTakeover && activeSpec != null) {
            globalKnowledge.updateDownload(ModelDownloadStatus(activeSpec.name, 100f, false))
        }
    }

    fun isTakeoverActive(): Boolean {
        val s = _state.value
        return s.isTakeoverEnabled && s.activeModelId != null && s.activeModelId in s.downloadedIds
    }

    fun hasAnyDownloadedModel(): Boolean = _state.value.downloadedIds.isNotEmpty()

    fun getActiveModelSpec(): GgufModelSpec? {
        val id = _state.value.activeModelId ?: return null
        return CATALOG.find { it.id == id }
    }

    fun setTakeoverEnabled(enabled: Boolean) {
        val current = _state.value
        val targetId = current.activeModelId ?: current.downloadedIds.firstOrNull()
        if (enabled && targetId == null) {
            _state.update {
                it.copy(
                    isTakeoverEnabled = false,
                    statusMessage = "Descarcă mai întâi un model GGUF din catalog pentru a activa modul local."
                )
            }
            return
        }

        prefs.edit()
            .putString(KEY_ACTIVE_MODEL_ID, targetId)
            .putBoolean(KEY_TAKEOVER_ENABLED, enabled)
            .apply()

        val spec = CATALOG.find { it.id == targetId }
        _state.update {
            it.copy(
                activeModelId = targetId,
                isTakeoverEnabled = enabled,
                statusMessage = if (enabled && spec != null) {
                    "PRELUARE ACTIVĂ: ${spec.name} preia toate comenzile din aplicație."
                } else {
                    "Mod preluare locală dezactivat. Aplicația folosește API-urile AI gratuite."
                }
            )
        }

        if (enabled && spec != null) {
            scope.launch { ensureModelLoaded(spec) }
        } else {
            scope.launch { unloadCurrentModel() }
        }
    }

    fun activateModel(modelId: String, enableTakeover: Boolean = true) {
        val spec = CATALOG.find { it.id == modelId } ?: return
        if (modelId !in _state.value.downloadedIds) {
            _state.update { it.copy(statusMessage = "Modelul ${spec.name} nu este descărcat încă.") }
            return
        }

        prefs.edit()
            .putString(KEY_ACTIVE_MODEL_ID, modelId)
            .putBoolean(KEY_TAKEOVER_ENABLED, enableTakeover)
            .apply()

        _state.update {
            it.copy(
                activeModelId = modelId,
                isTakeoverEnabled = enableTakeover,
                statusMessage = if (enableTakeover) {
                    "Încărcare ${spec.name} în memorie (preia toate comenzile)..."
                } else {
                    "Model selectat: ${spec.name}."
                }
            )
        }

        scope.launch {
            val loaded = ensureModelLoaded(spec)
            if (loaded) {
                globalKnowledge.updateDownload(ModelDownloadStatus(spec.name, 100f, false))
                globalKnowledge.logEvent("GGUF_LOCAL", "Model activat: ${spec.name} (preluare totală=$enableTakeover)", 5)
            }
        }
    }

    fun downloadModel(modelId: String) {
        val spec = CATALOG.find { it.id == modelId } ?: return
        if (activeDownloadJobs[modelId]?.isActive == true) return

        val job = scope.launch {
            val partFile = File(modelsDir, "${spec.fileName}.part")
            val finalFile = getModelFile(spec)

            _state.update { s ->
                s.copy(
                    downloadStates = s.downloadStates + (
                        modelId to GgufModelDownloadState(modelId = modelId, isDownloading = true)
                    ),
                    statusMessage = "Se descarcă ${spec.name} (~${spec.approxSizeMb} MB)..."
                )
            }
            globalKnowledge.updateDownload(ModelDownloadStatus(spec.name, 1f, true))

            try {
                val request = Request.Builder()
                    .url(spec.downloadUrl)
                    .header("User-Agent", "OmniSovereignLab/2.1 (Android GGUF Catalog)")
                    .build()

                downloadClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Serverul HuggingFace a răspuns cu HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IllegalStateException("Răspuns gol de la server")
                    val totalBytes = body.contentLength().takeIf { it > 0 }
                        ?: (spec.approxSizeMb.toLong() * 1024L * 1024L)

                    var downloadedBytes = 0L
                    val buffer = ByteArray(64 * 1024)
                    val startTime = System.currentTimeMillis()
                    var lastEmit = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            while (isActive) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloadedBytes += read

                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 350L) {
                                    lastEmit = now
                                    val elapsedSec = ((now - startTime).coerceAtLeast(1L)) / 1000f
                                    val speedMb = (downloadedBytes / (1024f * 1024f)) / elapsedSec
                                    val progress = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.99f)

                                    _state.update { s ->
                                        s.copy(
                                            downloadStates = s.downloadStates + (
                                                modelId to GgufModelDownloadState(
                                                    modelId = modelId,
                                                    isDownloading = true,
                                                    progress = progress,
                                                    downloadedBytes = downloadedBytes,
                                                    totalBytes = totalBytes,
                                                    speedMbPerSec = speedMb
                                                )
                                            )
                                        )
                                    }
                                    globalKnowledge.updateDownload(
                                        ModelDownloadStatus(spec.name, progress * 100f, true)
                                    )
                                }
                            }
                        }
                    }
                }

                if (!isValidGgufFile(partFile)) {
                    partFile.delete()
                    throw IllegalStateException("Fișierul descărcat nu are antet valid GGUF.")
                }

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }

                _state.update { s ->
                    s.copy(
                        downloadStates = s.downloadStates - modelId,
                        statusMessage = "${spec.name} descărcat complet! Apasă Activează pentru preluare locală."
                    )
                }
                globalKnowledge.updateDownload(ModelDownloadStatus(spec.name, 100f, false))
                refreshLocalInventory()
            } catch (_: CancellationException) {
                partFile.delete()
                _state.update { s ->
                    s.copy(
                        downloadStates = s.downloadStates - modelId,
                        statusMessage = "Descărcarea ${spec.name} a fost anulată."
                    )
                }
                globalKnowledge.updateDownload(ModelDownloadStatus("", 0f, false))
            } catch (e: Exception) {
                partFile.delete()
                Timber.e(e, "GGUF download failed for $modelId")
                _state.update { s ->
                    s.copy(
                        downloadStates = s.downloadStates + (
                            modelId to GgufModelDownloadState(
                                modelId = modelId,
                                isDownloading = false,
                                error = e.message ?: "Eroare la descărcare"
                            )
                        ),
                        statusMessage = "Eroare descărcare ${spec.name}: ${e.message}"
                    )
                }
                globalKnowledge.updateDownload(ModelDownloadStatus("", 0f, false))
            } finally {
                activeDownloadJobs.remove(modelId)
            }
        }
        activeDownloadJobs[modelId] = job
    }

    fun cancelDownload(modelId: String) {
        activeDownloadJobs[modelId]?.cancel()
        activeDownloadJobs.remove(modelId)
    }

    fun deleteModel(modelId: String) {
        cancelDownload(modelId)
        val spec = CATALOG.find { it.id == modelId } ?: return
        scope.launch {
            if (loadedModelId == modelId) {
                unloadCurrentModel()
            }
            getModelFile(spec).delete()
            File(modelsDir, "${spec.fileName}.part").delete()
            refreshLocalInventory()
        }
    }

    suspend fun generate(
        prompt: String,
        systemPrompt: String = FreeAiEngine.DEFAULT_SYSTEM_PROMPT,
        maxTokens: Int = 256
    ): String? = withContext(Dispatchers.IO) {
        val spec = getActiveModelSpec()
            ?: CATALOG.firstOrNull { it.id in _state.value.downloadedIds }
            ?: return@withContext null

        if (!ensureModelLoaded(spec)) {
            return@withContext null
        }

        return@withContext modelMutex.withLock {
            val activeModel = loadedModel ?: return@withLock null
            try {
                val cleanPrompt = prompt.trim().take(2400)
                val cleanSystem = systemPrompt.trim().take(480)
                val boundedMaxTokens = maxTokens.coerceIn(64, 384)
                val request = ChatRequest.empty()
                    .appendMessage("system", cleanSystem)
                    .appendMessage("user", cleanPrompt)
                    .withInferenceCustomizer { params ->
                        params
                            .withNPredict(boundedMaxTokens)
                            .withTemperature(0.65f)
                            .withTopP(0.9f)
                            .withTopK(40)
                            .withMinP(0.05f)
                            .withRepeatPenalty(1.18f)
                            .withRepeatLastN(64)
                            .withFrequencyPenalty(0.15f)
                            .withPresencePenalty(0.10f)
                            .withTMaxPredictMs(45_000)
                            .withStopStrings("<|im_end|>", "<|eot_id|>", "</s>", "<|endoftext|>")
                    }

                val startMs = System.currentTimeMillis()
                val response = activeModel.chat(request)
                val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000f
                val text = sanitizeGeneratedText(response.firstContent ?: "")
                val tps = response.timings?.predictedPerSecond?.toFloat()
                    ?.takeIf { it.isFinite() && it > 0f }
                    ?: ((response.usage?.completionTokens ?: 0L).toFloat() / elapsedSec)
                        .takeIf { it.isFinite() && it >= 0f }
                    ?: 0f

                _state.update {
                    it.copy(
                        lastTokensPerSec = tps,
                        statusMessage = "GGUF Activ (${spec.name}) • ${"%.1f".format(tps)} tok/s"
                    )
                }
                if (text.isNotBlank()) text else null
            } catch (t: Throwable) {
                Timber.e(t, "Native GGUF inference error")
                _state.update {
                    it.copy(statusMessage = "Eroare inferență GGUF (${spec.name}): ${t.message}")
                }
                null
            }
        }
    }

    private fun sanitizeGeneratedText(raw: String): String {
        return raw
            .replace("<|im_start|>assistant", "")
            .replace("<|im_end|>", "")
            .replace("<|eot_id|>", "")
            .replace("<|endoftext|>", "")
            .replace("<|assistant|>", "")
            .replace("</s>", "")
            .replace("\uFFFD", "")
            .trim()
    }

    private suspend fun ensureModelLoaded(spec: GgufModelSpec): Boolean = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            _state.update {
                it.copy(
                    isLoadingModel = false,
                    isModelLoadedInRam = false,
                    statusMessage = "Motorul nativ GGUF necesită Android 9+ (se folosesc API-urile AI gratuite)."
                )
            }
            return@withContext false
        }

        val file = getModelFile(spec)
        if (!isValidGgufFile(file)) return@withContext false

        modelMutex.withLock {
            if (loadedModel != null && loadedModelId == spec.id) {
                return@withLock true
            }
            releaseLoadedModelLocked()
            _state.update {
                it.copy(isLoadingModel = true, statusMessage = "Se încarcă ${spec.name} în llama.cpp...")
            }
            return@withLock try {
                val cpuThreads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 6)
                val modelParams = ModelParameters()
                    .setModel(file.absolutePath)
                    .setCtxSize(2048)
                    .setThreads(cpuThreads)
                    .setThreadsBatch(cpuThreads)
                    .setGpuLayers(0)
                    .setParallel(1)
                val model = LlamaModel(modelParams)
                loadedModel = model
                loadedModelId = spec.id
                _state.update {
                    it.copy(
                        isLoadingModel = false,
                        isModelLoadedInRam = true,
                        statusMessage = "PRELUARE ACTIVĂ: ${spec.name} încărcat nativ ($cpuThreads thread-uri)."
                    )
                }
                true
            } catch (t: Throwable) {
                Timber.e(t, "Failed to load GGUF model natively via llama.cpp")
                _state.update {
                    it.copy(
                        isLoadingModel = false,
                        isModelLoadedInRam = false,
                        statusMessage = "Modelul ${spec.name} necesită dispozitiv ARM64 (arm64-v8a): ${t.message}"
                    )
                }
                false
            }
        }
    }

    suspend fun unloadCurrentModel() = withContext(Dispatchers.IO) {
        modelMutex.withLock {
            releaseLoadedModelLocked()
        }
    }

    private suspend fun releaseLoadedModelLocked() {
        val current = loadedModel
        loadedModel = null
        loadedModelId = null
        if (current != null) {
            try {
                current.close()
            } catch (t: Throwable) {
                Timber.w(t, "Error releasing native Llama model")
            }
        }
        _state.update { it.copy(isModelLoadedInRam = false) }
    }

    private fun getModelFile(spec: GgufModelSpec): File = File(modelsDir, spec.fileName)

    private fun isValidGgufFile(file: File): Boolean {
        if (!file.exists() || file.length() < MIN_VALID_GGUF_BYTES) return false
        return try {
            file.inputStream().use { input ->
                val header = ByteArray(4)
                val read = input.read(header)
                read == 4 &&
                    header[0] == 'G'.code.toByte() &&
                    header[1] == 'G'.code.toByte() &&
                    header[2] == 'U'.code.toByte() &&
                    header[3] == 'F'.code.toByte()
            }
        } catch (_: Exception) {
            false
        }
    }
}
