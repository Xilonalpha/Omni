package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.data.SovereignMemoryDao
import com.chemscanner.omniscient.marrow.data.SovereignMemoryEntity
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * XILON NEURAL LATTICE (XNL) v5.0 - CONVERSATIONAL ANA + FREE AI CLOUD + LOCAL GGUF BRIDGE.
 *
 * Routes dialogue through FreeAiEngine (honoring Local GGUF Takeover Mode when active,
 * or Free Cloud AI APIs with real multi-turn memory) with ANA's natural conversational persona.
 */
@Singleton
class XilonNeuralLatticeService @Inject constructor(
    private val stealthIntel: SovereignStealthIntelligence,
    private val localEngine: LocalNeuralEngine,
    private val freeAiEngine: Lazy<FreeAiEngine>,
    private val ghostP2P: GhostP2PLink,
    private val hiveMind: HiveMindService,
    private val memoryDao: SovereignMemoryDao,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val haptics: HapticFeedbackService,
    private val sentinelService: Sentinel2SatelliteService,
    private val ttsService: TextToSpeechService
) {

    suspend fun computeSovereignIntelligence(
        prompt: String,
        conversationHistory: List<Pair<String, String>> = emptyList(),
        isVoiceMode: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        haptics.lightTick()
        globalKnowledge.logEvent("NEURAL_LATTICE", "ANA conversație activă (Free AI / GGUF Local)...", 4)

        val systemContext = buildString {
            append("Ești ANA, asistentul AI conversațional și vocal creat de Xilon în OmniSovereign Lab. ")
            append("Când ești întrebată cine ești sau cine te-a creat, te prezinți natural ca ANA, creată de Xilon. ")
            append("Răspunzi liber, cald, natural și inteligent în limba română (sau limba în care ți se vorbește) la absolut orice subiect, fără restricții artificiale de domeniu. ")
            if (isVoiceMode) {
                append("Ești într-o conversație vocală live hands-free: răspunde fluent, natural și concis (2-4 fraze clare, fără markdown, fără liste lungi cu simboluri), ca să sune excelent rostit cu voce tare. ")
                append("Dacă Xilon îți cere explicit o acțiune pe telefon (deschide YouTube, caută pe net, pune muzică, trimite email), poți include la final JSON-ul: {\"action\":\"INTENT_NAME\",\"params\":{\"key\":\"value\"}}. ")
            }
        }

        val fullHistory = if (conversationHistory.isNotEmpty()) {
            val lastEntry = conversationHistory.lastOrNull()
            if (lastEntry?.first == "user" && lastEntry.second == prompt) {
                conversationHistory
            } else {
                conversationHistory + ("user" to prompt)
            }
        } else {
            listOf("user" to prompt)
        }

        // Rutare reală prin FreeAiEngine (respectă Preluare Locală GGUF sau apelează API-urile AI gratuite cu istoric multi-turn)
        val response = freeAiEngine.get().generateConversation(
            history = fullHistory,
            systemPrompt = systemContext,
            preferredModel = FreeAiEngine.MODEL_FREE_AUTO
        )

        haptics.neuralPulse(0.9f)
        saveToMemory(prompt, response)

        return@withContext response
    }

    private suspend fun saveToMemory(query: String, response: String) {
        try {
            memoryDao.insertMemory(
                SovereignMemoryEntity(
                    module = "FREE_AI_SYNTH",
                    description = "${query.take(40)} -> ${response.take(80)}",
                    importance = 4
                )
            )
        } catch (e: Exception) {
            Timber.w(e, "Could not save synthesis memory")
        }
    }
}
