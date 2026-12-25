package com.chemscanner.omniscient.marrow.ml

import com.chemscanner.omniscient.marrow.services.FreeAiEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * MISTRAL FREE FALLBACK ENGINE v3.0 (100% ZERO-COST / NO PAID KEYS)
 * Two-tier completely free approach:
 * 1. Local Ollama (fastest, free, offline)
 * 2. FreeAiEngine Mistral keyless endpoint (free, zero API key)
 */
@Singleton
class MistralFallbackEngine @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val freeAiEngine: FreeAiEngine
) {
    private val ollamaLocalUrl = "http://localhost:11434/api/generate"

    suspend fun generateViaOllama(
        prompt: String,
        model: String = "mistral"
    ): String? = withContext(Dispatchers.IO) {
        if (!isOllamaAvailable()) return@withContext null

        try {
            val json = JSONObject().apply {
                put("model", model)
                put("prompt", prompt)
                put("stream", false)
                put("temperature", 0.7)
                put("top_p", 0.9)
            }

            val request = Request.Builder()
                .url(ollamaLocalUrl)
                .post(json.toString().toRequestBody("application/json".toMediaType()))
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: return@withContext null
                    val jsonResp = JSONObject(body)
                    val output = jsonResp.optString("response", "").trim()

                    if (output.isNotEmpty()) {
                        Timber.d("MISTRAL_OLLAMA: Generated ${output.length} chars")
                        return@withContext output
                    }
                }
            }
        } catch (e: Exception) {
            Timber.d("MISTRAL_OLLAMA: Error - ${e.message}")
        }

        return@withContext null
    }

    suspend fun generateViaMistralAPI(
        prompt: String,
        maxTokens: Int = 512
    ): String? = withContext(Dispatchers.IO) {
        try {
            freeAiEngine.generateText(
                prompt = prompt,
                preferredModel = FreeAiEngine.MODEL_FREE_MISTRAL
            )
        } catch (e: Exception) {
            Timber.w("FREE_MISTRAL: Fallback failed - ${e.message}")
            null
        }
    }

    private suspend fun isOllamaAvailable(): Boolean = withContext(Dispatchers.IO) {
        return@withContext try {
            val request = Request.Builder()
                .url("$ollamaLocalUrl?check=true")
                .head()
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                response.isSuccessful
            }
        } catch (e: Exception) {
            false
        }
    }
}
