package com.chemscanner.omniscient.marrow.services

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * FREE MULTIMODAL VISION SERVICE v4.0 (100% ZERO-COST / NO PAID KEYS).
 * Uses FreeAiEngine (Pollinations Vision + Local ML Kit + PubChem free API).
 */
@Singleton
class GeminiVisionService @Inject constructor(
    private val keyVault: SovereignKeyVault,
    private val geminiService: GeminiService,
    private val freeAiEngine: FreeAiEngine
) {
    suspend fun getChemicalDataFromImage(bitmap: Bitmap, prompt: String): String? = withContext(Dispatchers.IO) {
        try {
            freeAiEngine.analyzeImage(bitmap, prompt)
        } catch (e: Exception) {
            Timber.e(e, "Marrow: Free Vision Service Fault")
            null
        }
    }
}
