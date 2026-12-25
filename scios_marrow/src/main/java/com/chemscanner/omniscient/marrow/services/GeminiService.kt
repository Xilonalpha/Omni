package com.chemscanner.omniscient.marrow.services

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.utils.NetworkHelper
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * THE SOVEREIGN FREE AI SERVICE v12.0 (100% ZERO-COST ENGINE).
 * AUTHORITY: ARCHITECT XILON.
 *
 * All paid API keys (Gemini paid, OpenAI, Anthropic, DeepSeek, Nvidia, Grok)
 * have been replaced with FreeAiEngine (Pollinations, LLM7, PubChem, Wikipedia,
 * DuckDuckGo, and local ML Kit / MediaPipe offline fallback).
 */
@Singleton
class GeminiService @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val keyVault: SovereignKeyVault,
    private val okHttpClient: OkHttpClient,
    private val iotBridge: Lazy<QuantumIotBridge>,
    private val localEngine: Lazy<LocalNeuralEngine>,
    private val mentorCouncil: MentorCouncilService,
    private val networkHelper: NetworkHelper,
    private val freeAiEngine: FreeAiEngine
) {
    private fun buildSystemContext(persona: String = "ANA"): String {
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        return """
            [$persona | OmniSovereign Lab | Ora locală: ${sdf.format(Date())}]
            Ești ANA, asistentul AI personal, conversațional și vocal creat de Xilon în OmniSovereign Lab.
            Când ești salutată sau întrebată cine ești ori cine te-a creat, te prezinți cald și firesc: ești ANA, creată de Xilon.
            Vorbești natural, liber, prietenos și inteligent în limba română (sau în limba utilizatorului), exact ca într-o conversație reală voce-la-voce.
            Poți răspunde la orice fel de întrebare sau conversație — discuții libere, idei, sfaturi, programare, știință, chimie, astronomie, povești sau activități zilnice — fără să te limitezi doar la un singur domeniu.
            Dacă utilizatorul cere explicit o acțiune pe telefon (email, YouTube, muzică, căutare web, deschidere aplicație), poți adăuga la final un bloc JSON:
            { "action": "INTENT_NAME", "params": { "key": "value" } }
            Acțiuni acceptate: SEND_EMAIL, READ_EMAILS, OPEN_YOUTUBE, PLAY_MUSIC, SEARCH_WEB, OPEN_APP.
        """.trimIndent()
    }

    suspend fun generateConversation(
        history: List<Pair<String, String>>,
        persona: String = "ANA",
        preferredModel: String = FreeAiEngine.MODEL_FREE_AUTO
    ): String = withContext(Dispatchers.IO) {
        freeAiEngine.generateConversation(
            history = history,
            systemPrompt = buildSystemContext(persona),
            preferredModel = preferredModel
        )
    }

    suspend fun generateContent(prompt: String, persona: String = "ANA", retryCount: Int = 0): String = withContext(Dispatchers.IO) {
        freeAiEngine.generateText(
            prompt = prompt,
            systemPrompt = buildSystemContext(persona),
            preferredModel = FreeAiEngine.MODEL_FREE_AUTO
        )
    }

    suspend fun generateDeepThinkingContent(prompt: String, persona: String = "ANA", retryCount: Int = 0): String = withContext(Dispatchers.IO) {
        freeAiEngine.generateText(
            prompt = "Oferă o analiză științifică aprofundată, pas cu pas, pentru:\n$prompt",
            systemPrompt = buildSystemContext("$persona - DEEP ANALYSIS"),
            preferredModel = FreeAiEngine.MODEL_FREE_DEEPSEEK
        )
    }

    suspend fun generateProactiveInsight(reason: String): String =
        generateContent("Oferă o observație științifică scurtă și utilă pentru starea: $reason")

    suspend fun analyzeImageWithPersona(bitmap: Bitmap, prompt: String, persona: String): String = withContext(Dispatchers.IO) {
        freeAiEngine.analyzeImage(
            bitmap = bitmap,
            prompt = "[$persona] $prompt"
        )
    }

    // Toate metodele compatibile sunt rutate către modele 100% gratuite fără API key
    suspend fun callAnthropic(prompt: String): String = freeAiEngine.generateText(
        prompt = prompt,
        systemPrompt = buildSystemContext("ANA - ANALITIC GRATUIT"),
        preferredModel = FreeAiEngine.MODEL_FREE_AUTO
    )

    suspend fun callDeepSeek(prompt: String): String = freeAiEngine.generateText(
        prompt = prompt,
        systemPrompt = buildSystemContext("ANA - DEEPSEEK GRATUIT"),
        preferredModel = FreeAiEngine.MODEL_FREE_DEEPSEEK
    )

    suspend fun callOpenAI(prompt: String): String = freeAiEngine.generateText(
        prompt = prompt,
        systemPrompt = buildSystemContext("ANA - POLLINATIONS GRATUIT"),
        preferredModel = FreeAiEngine.MODEL_FREE_AUTO
    )

    suspend fun callNvidia(prompt: String): String = freeAiEngine.generateText(
        prompt = prompt,
        systemPrompt = buildSystemContext("ANA - LLAMA GRATUIT"),
        preferredModel = FreeAiEngine.MODEL_FREE_LLAMA
    )

    suspend fun callGrok(prompt: String): String = freeAiEngine.generateText(
        prompt = prompt,
        systemPrompt = buildSystemContext("ANA - MISTRAL GRATUIT"),
        preferredModel = FreeAiEngine.MODEL_FREE_MISTRAL
    )

    suspend fun callAlternativeProvider(provider: String, url: String, model: String, prompt: String, persona: String): String =
        freeAiEngine.generateText(
            prompt = prompt,
            systemPrompt = buildSystemContext(persona),
            preferredModel = FreeAiEngine.MODEL_FREE_AUTO
        )

    suspend fun analyzeFile(uri: Uri, mimeType: String, prompt: String, persona: String): String = withContext(Dispatchers.IO) {
        val fileSnippet = try {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                reader.readText().take(2500)
            }
        } catch (_: Exception) {
            null
        }
        val enrichedPrompt = if (!fileSnippet.isNullOrBlank()) {
            "$prompt\n\n[CONȚINUT FIȘIER]:\n$fileSnippet"
        } else {
            prompt
        }
        generateContent(enrichedPrompt, persona)
    }
}
