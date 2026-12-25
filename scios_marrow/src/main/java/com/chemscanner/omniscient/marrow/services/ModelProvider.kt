package com.chemscanner.omniscient.marrow.services

import timber.log.Timber
import kotlinx.coroutines.delay
import kotlin.math.pow

/**
 * THE MARROW FREE MODEL PROVIDER v6.0 (100% ZERO-COST / NO PAID API KEYS)
 * AUTHORITY: ARCHITECT XILON
 * MISSION: Free, keyless AI model routing with $0.00 cost across all providers.
 */
object ModelProvider {

    // ==================== MODELE 100% GRATUITE (FĂRĂ API KEY / $0.00) ====================
    const val FREE_POLLINATIONS_AUTO = "openai"
    const val FREE_POLLINATIONS_MISTRAL = "mistral"
    const val FREE_POLLINATIONS_LLAMA = "llama"
    const val FREE_POLLINATIONS_DEEPSEEK = "deepseek"
    const val FREE_LLM7_PUBLIC = "llm7-free"
    const val FREE_LOCAL_OFFLINE = "local-gemma-mlkit"

    // Compatibilitate cu constantele existente (toate mapate pe modele 100% gratuite)
    const val GEMINI_3_5_FLASH = FREE_POLLINATIONS_AUTO
    const val GEMINI_3_1_PRO = FREE_POLLINATIONS_DEEPSEEK
    const val GPT_5_5 = FREE_POLLINATIONS_AUTO
    const val GPT_5_5_PRO = FREE_POLLINATIONS_AUTO
    const val GROK_4_3 = FREE_POLLINATIONS_MISTRAL
    const val CLAUDE_OPUS_4_7 = FREE_POLLINATIONS_AUTO
    const val CLAUDE_SONNET_4_6 = FREE_POLLINATIONS_AUTO
    const val LLAMA_4_MAVERICK = FREE_POLLINATIONS_LLAMA
    const val NEMOTRON_3_SUPER = FREE_POLLINATIONS_LLAMA
    const val DEEPSEEK_V4_PRO = FREE_POLLINATIONS_DEEPSEEK

    const val GEMINI_MODEL_NAME = FREE_POLLINATIONS_AUTO
    const val DEEP_THINK_MODEL_NAME = FREE_POLLINATIONS_DEEPSEEK
    const val VISION_MODEL_NAME = FREE_POLLINATIONS_AUTO
    val GEMINI_FALLBACK_MODELS = listOf(
        FREE_POLLINATIONS_AUTO,
        FREE_POLLINATIONS_MISTRAL,
        FREE_POLLINATIONS_LLAMA,
        FREE_LLM7_PUBLIC,
        FREE_LOCAL_OFFLINE
    )
    const val CLAUDE_3_5_SONNET = FREE_POLLINATIONS_AUTO
    const val DEEPSEEK_V3 = FREE_POLLINATIONS_DEEPSEEK
    const val GPT_4O_LATEST = FREE_POLLINATIONS_AUTO
    const val NVIDIA_NEMOTRON_LATEST = FREE_POLLINATIONS_LLAMA
    const val GROK_2_LATEST = FREE_POLLINATIONS_MISTRAL

    const val ACTIVE_SOVEREIGN_PROVIDER = FREE_POLLINATIONS_AUTO

    private const val MAX_RETRIES = 3
    private const val BASE_DELAY_MS = 500L

    // Toate modelele sunt 100% GRATUITE ($0.00 / 1M tokens)
    private val modelCostMap = mapOf(
        FREE_POLLINATIONS_AUTO to 0.0,
        FREE_POLLINATIONS_MISTRAL to 0.0,
        FREE_POLLINATIONS_LLAMA to 0.0,
        FREE_POLLINATIONS_DEEPSEEK to 0.0,
        FREE_LLM7_PUBLIC to 0.0,
        FREE_LOCAL_OFFLINE to 0.0
    )

    fun estimateTokens(text: String): Int {
        if (text.isBlank()) return 0
        val charCount = text.length
        val wordCount = text.split(Regex("\\s+")).size
        var tokens = (charCount / 4.0).toInt()
        tokens += (wordCount / 15)
        tokens += (text.count { it in ".,;:!?{}[]()\"'" } / 8)
        if (text.contains(Regex("""[{}[\]()=+\-*/<>]"""))) {
            tokens = (tokens * 1.15).toInt()
        }
        return tokens.coerceAtLeast(1)
    }

    fun estimateCost(
        modelId: String,
        inputText: String,
        estimatedOutputTokens: Int? = null
    ): Double = 0.0

    private val modelHealth = mutableMapOf<String, Boolean>()
    private val failureCount = mutableMapOf<String, Int>()

    init {
        getAvailableModels().values.forEach { model ->
            modelHealth[model] = true
            failureCount[model] = 0
        }
    }

    private val fallbackChains = mapOf(
        "DEFAULT" to listOf(FREE_POLLINATIONS_AUTO, FREE_POLLINATIONS_MISTRAL, FREE_LLM7_PUBLIC, FREE_LOCAL_OFFLINE),
        "REASONING" to listOf(FREE_POLLINATIONS_DEEPSEEK, FREE_POLLINATIONS_AUTO, FREE_POLLINATIONS_LLAMA, FREE_LOCAL_OFFLINE),
        "VISION" to listOf(FREE_POLLINATIONS_AUTO, FREE_LOCAL_OFFLINE),
        "FAST" to listOf(FREE_POLLINATIONS_AUTO, FREE_POLLINATIONS_MISTRAL, FREE_LOCAL_OFFLINE),
        "CODE" to listOf(FREE_POLLINATIONS_DEEPSEEK, FREE_POLLINATIONS_AUTO, FREE_POLLINATIONS_MISTRAL),
        "CHEAP" to listOf(FREE_POLLINATIONS_AUTO, FREE_POLLINATIONS_MISTRAL, FREE_LOCAL_OFFLINE)
    )

    fun getAvailableModels(): Map<String, String> {
        return mapOf(
            "FREE_AUTO" to FREE_POLLINATIONS_AUTO,
            "FREE_MISTRAL" to FREE_POLLINATIONS_MISTRAL,
            "FREE_LLAMA" to FREE_POLLINATIONS_LLAMA,
            "FREE_DEEPSEEK" to FREE_POLLINATIONS_DEEPSEEK,
            "FREE_LLM7" to FREE_LLM7_PUBLIC,
            "FREE_LOCAL_OFFLINE" to FREE_LOCAL_OFFLINE,
            "SOVEREIGN_DEFAULT" to ACTIVE_SOVEREIGN_PROVIDER
        )
    }

    suspend fun getModelWithCostAwareness(
        taskType: String = "DEFAULT",
        inputText: String? = null,
        preferCheap: Boolean = true,
        maxRetries: Int = MAX_RETRIES
    ): String {
        val chain = fallbackChains[taskType] ?: fallbackChains["DEFAULT"]!!
        for (attempt in 0..maxRetries) {
            for (model in chain) {
                if (!isModelHealthy(model)) continue
                Timber.d("MARROW FREE: [$taskType] -> $model | Cost: \$0.00 (FREE)")
                return model
            }
            if (attempt < maxRetries) {
                delay((BASE_DELAY_MS * (1.5.pow(attempt))).toLong())
            }
        }
        return ACTIVE_SOVEREIGN_PROVIDER
    }

    fun reportModelHealth(modelId: String, isHealthy: Boolean) {
        modelHealth[modelId] = isHealthy
        if (isHealthy) failureCount[modelId] = 0
    }

    private fun isModelHealthy(modelId: String): Boolean = modelHealth.getOrDefault(modelId, true)

    fun resetFailureTracking() {
        failureCount.clear()
        modelHealth.keys.forEach { modelHealth[it] = true }
    }

    fun initializeRegistry() {
        val total = getAvailableModels().size
        Timber.d("MARROW FREE REGISTRY v6.0: $total keyless free models active ($0.00 cost)")
    }
}