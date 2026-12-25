package com.chemscanner.omniscient.marrow.services

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * FREE TEXT SERVICE v4.0 (100% ZERO-COST / NO PAID KEYS).
 * Powered by FreeAiEngine (Pollinations, LLM7, Wikipedia/PubChem, Local Offline).
 */
@Singleton
open class GeminiTextService @Inject constructor(
    private val keyVault: SovereignKeyVault,
    private val geminiService: GeminiService,
    private val freeAiEngine: FreeAiEngine
) {
    open suspend fun generateContent(prompt: String): String? = withContext(Dispatchers.IO) {
        try {
            freeAiEngine.generateText(prompt)
        } catch (e: Exception) {
            Timber.e(e, "Marrow: Free Text Service Fault")
            null
        }
    }
}
