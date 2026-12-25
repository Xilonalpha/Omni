package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SOVEREIGN FREE ACCESS VAULT v4.0 (100% ZERO-PAID-API MODE).
 * AUTHORITY: ARCHITECT XILON.
 *
 * Eliminated all paid API keys (OpenAI, Anthropic, Gemini paid, Grok, DeepSeek, Nvidia).
 * All AI processing uses FreeAiEngine (Pollinations, LLM7, PubChem, Wikipedia, ML Kit Local).
 * NASA Open APIs use the official free keyless "DEMO_KEY".
 */
@Singleton
class SovereignKeyVault @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository
) {
    companion object {
        const val NASA_FREE_DEMO_KEY = "DEMO_KEY"
        const val FREE_ENGINE_MODE = "FREE_KEYLESS_ENGINE"
    }

    fun getKey(provider: String): String {
        return when (provider.uppercase()) {
            "NASA" -> NASA_FREE_DEMO_KEY
            else -> FREE_ENGINE_MODE
        }
    }

    fun getPoolSize(): Int = 1

    fun reportKeyFailure(key: String, reason: String) {
        Timber.d("FREE_ENGINE: Endpoint rotation notice ($reason). No paid keys in use.")
    }

    fun getActiveKey(): String = FREE_ENGINE_MODE
    fun getProviderKey(p: String): String = getKey(p)
}
