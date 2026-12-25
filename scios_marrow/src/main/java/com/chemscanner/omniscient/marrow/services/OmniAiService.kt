package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.utils.XilonProfManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * OMNI-AI FREE SERVICE v8.0 (FREE CLOUD AI + LOCAL GGUF TAKEOVER).
 * All models route directly through FreeAiEngine so every screen gets real Free AI APIs
 * (or the user's active local GGUF model when Takeover Mode is enabled) — never the XNL stub.
 */
@Singleton
@Suppress("unused", "SpellCheckingInspection")
class OmniAiService @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val keyVault: SovereignKeyVault,
    private val mentorCouncil: MentorCouncilService,
    private val blockchainNotary: BlockchainNotaryService,
    private val xilonProf: XilonProfManager,
    private val neuralLattice: XilonNeuralLatticeService,
    private val geminiService: GeminiService,
    private val freeAiEngine: FreeAiEngine
) {

    enum class AiModel {
        GEMINI, GROK, DEEPSEEK, TAVILY_SEARCH, HUGGINGFACE,
        NVIDIA_OVERDRIVE, CLAUDE, OPENAI, XILON_LATTICE
    }

    suspend fun generateSupremeInsight(prompt: String, preferredModel: AiModel = AiModel.GEMINI): String {
        if (preferredModel == AiModel.TAVILY_SEARCH) {
            return freeAiEngine.searchFreeWeb(prompt)
        }

        val context = globalKnowledge.getImportantHistoricalContext()
        val enrichedPrompt = if (context.isNotBlank()) {
            "[CONTEXT_SISTEM]: $context\n[SOLICITARE]: $prompt"
        } else {
            prompt
        }

        val freeModelName = when (preferredModel) {
            AiModel.GEMINI -> FreeAiEngine.MODEL_FREE_AUTO
            AiModel.GROK -> FreeAiEngine.MODEL_FREE_MISTRAL
            AiModel.DEEPSEEK -> FreeAiEngine.MODEL_FREE_DEEPSEEK
            AiModel.HUGGINGFACE -> FreeAiEngine.MODEL_FREE_MISTRAL
            AiModel.NVIDIA_OVERDRIVE -> FreeAiEngine.MODEL_FREE_LLAMA
            AiModel.CLAUDE -> FreeAiEngine.MODEL_FREE_AUTO
            AiModel.OPENAI -> FreeAiEngine.MODEL_FREE_AUTO
            AiModel.TAVILY_SEARCH -> FreeAiEngine.MODEL_FREE_SEARCH
            AiModel.XILON_LATTICE -> FreeAiEngine.MODEL_FREE_AUTO
        }

        return freeAiEngine.generateText(
            prompt = enrichedPrompt,
            preferredModel = freeModelName
        )
    }

    suspend fun getSovereignIntelligence(prompt: String): String =
        generateSupremeInsight(prompt, AiModel.GEMINI)

    suspend fun ingestMarketIntelligence(prompt: String): String = withContext(Dispatchers.IO) {
        val verdict = generateSupremeInsight(prompt, AiModel.GEMINI)
        globalKnowledge.logEvent("COUNCIL", "Analiză AI gratuită generată.", 4)
        return@withContext verdict
    }
}
