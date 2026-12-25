package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SOVEREIGN FREE INTELLIGENCE v2.0
 * AUTHORITY: ARCHITECT XILON.
 * MISSION: Zero-API-Key, Zero-Subscription Intelligence Acquisition via FreeAiEngine.
 */
@Singleton
class SovereignStealthIntelligence @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val localEngine: LocalNeuralEngine,
    private val knowledgeBase: SovereignKnowledgeBase,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val freeAiEngine: Lazy<FreeAiEngine>
) {
    /**
     * Obține un răspuns 100% gratuit fără API-uri cu plată.
     */
    suspend fun getAutonomousResponse(query: String): String = withContext(Dispatchers.Default) {
        globalKnowledge.logEvent("FREE_AI", "Protocol sinteză gratuită: ${query.take(60)}", 3)

        val hardcodedResponse = checkInternalKnowledge(query)
        if (hardcodedResponse != null) return@withContext "[KNOWLEDGE_BASE]: $hardcodedResponse"

        return@withContext freeAiEngine.get().searchFreeWeb(query)
    }

    private fun checkInternalKnowledge(query: String): String? {
        val parts = query.split(" ", ",")
        if (parts.size >= 2) {
            return knowledgeBase.getKnowledge(parts[0], parts[1])
        }
        return knowledgeBase.synthesizeLogic(query)
    }
}
