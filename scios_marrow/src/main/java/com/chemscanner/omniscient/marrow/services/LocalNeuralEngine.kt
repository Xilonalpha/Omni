package com.chemscanner.omniscient.marrow.services

import android.content.Context
import android.graphics.Bitmap
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * THE LOCAL NEURAL ENGINE v7.0 (GGUF-FIRST LOCAL ENGINE).
 * Uses the user's downloaded local GGUF model (llama.cpp) plus ML Kit on-device vision
 * and offline scientific reference synthesis.
 */
@Singleton
class LocalNeuralEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val knowledgeBase: SovereignKnowledgeBase,
    private val localGgufEngine: Lazy<LocalGgufEngineService>
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _isModelLoaded = MutableStateFlow(false)
    val isModelLoaded: StateFlow<Boolean> = _isModelLoaded

    private val labeler by lazy {
        ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
    }

    init {
        checkModelFilePresence()
    }

    private fun checkModelFilePresence() {
        scope.launch(Dispatchers.IO) {
            _isModelLoaded.value = localGgufEngine.get().isTakeoverActive() ||
                localGgufEngine.get().hasAnyDownloadedModel()
        }
    }

    suspend fun analyzeImageLocal(bitmap: Bitmap, userPrompt: String): String = withContext(Dispatchers.Default) {
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val labels = labeler.process(image).await()
            val visualContext = labels.take(5).joinToString(", ") { it.text }

            val augmentedPrompt = """
                [VIZIUNE LOCALĂ ML KIT]: Elemente detectate: $visualContext.
                [SOLICITARE UTILIZATOR]: $userPrompt
                Oferă o analiză clară și utilă bazată pe aceste observații vizuale.
            """.trimIndent()

            return@withContext generateResponse(augmentedPrompt)
        } catch (_: Exception) {
            return@withContext "Analiza vizuală locală nu a putut identifica etichete clare în această imagine."
        }
    }

    suspend fun generateResponse(prompt: String): String {
        if (prompt.isBlank()) return "Te ascult."

        // 1. Prioritize downloaded local GGUF model via llama.cpp
        val gguf = localGgufEngine.get()
        if (gguf.hasAnyDownloadedModel()) {
            _isModelLoaded.value = true
            gguf.generate(prompt)?.let { return it }
        }

        // 2. Offline scientific reference database
        val heuristicResponse = knowledgeBase.synthesizeLogic(prompt)
        if (heuristicResponse != null) return heuristicResponse

        return "Nu există niciun model local GGUF activ și conexiunea la API-urile gratuite este indisponibilă. Deschide Catalogul Local GGUF pentru a descărca un model mic (ex. SmolLM2 135M sau Qwen 2.5 0.5B) pentru rulare 100% offline."
    }
}
