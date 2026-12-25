package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.data.dao.CachedReactionDao
import com.chemscanner.omniscient.marrow.data.models.CachedReaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReactionSimulator @Inject constructor(
    private val geminiTextService: GeminiTextService,
    private val cachedReactionDao: CachedReactionDao,
    private val sovereignKnowledge: SovereignKnowledgeBase
) {
    suspend fun simulateReaction(reactant1: String, reactant2: String): String = withContext(Dispatchers.IO) {
        val r1 = reactant1.trim()
        val r2 = reactant2.trim()
        if (r1.isBlank() || r2.isBlank()) return@withContext "Introduceți ambii reactanți."

        // 1. Check Sovereign Knowledge Base first (offline reference)
        val knownFact = sovereignKnowledge.getKnowledge(r1, r2)
        if (knownFact != null) return@withContext knownFact

        // 2. Check Local Room Cache (previous verified simulations)
        val cachedResult = cachedReactionDao.getReaction(r1, r2)
        if (cachedResult != null && cachedResult.result.isNotBlank()) {
            return@withContext cachedResult.result
        }

        // 3. Query AI for structured thermodynamic & balanced reaction JSON
        val prompt = """
            Analizează științific reacția chimică dintre "$r1" și "$r2".
            Răspunde STRICT cu un obiect JSON valid (fără markdown, fără ```json) cu exact aceste câmpuri:
            {
              "equation": "ecuația chimică echilibrată (sau 'Nu reacționează în condiții standard')",
              "hazard_level": "SCĂZUT / MODERAT / RIDICAT / CRITIC + motiv scurt",
              "description": "explicație clară și precisă în limba română (mecanism, entalpie aproximativă, aplicații reale)",
              "stability_earth": "comportament în condiții normale pe Pământ (1 atm, 25°C)",
              "stability_mars": "comportament în condiții de presiune joasă CO2 (~6 mbar, -60°C)",
              "energy_points": [
                {"coord": 0.0, "energy": 0.0},
                {"coord": 0.5, "energy": 65.0},
                {"coord": 1.0, "energy": -40.0}
              ]
            }
            Valorile "energy" din energy_points trebuie să reflecte profilul calitativ real (endoterm vs exoterm, bariera de activare în kJ/mol).
        """.trimIndent()

        val onlineResult = geminiTextService.generateContent(prompt)
        val cleaned = onlineResult
            ?.trim()
            ?.removePrefix("```json")
            ?.removePrefix("```")
            ?.removeSuffix("```")
            ?.trim()

        if (!cleaned.isNullOrBlank() && !cleaned.startsWith("Eroare", ignoreCase = true)) {
            try {
                cachedReactionDao.insert(
                    CachedReaction(
                        reactant1 = r1,
                        reactant2 = r2,
                        result = cleaned
                    )
                )
            } catch (e: Exception) {
                Timber.w(e, "Failed to cache simulated reaction")
            }
            return@withContext cleaned
        }

        return@withContext "Simularea a eșuat. Verificați conexiunea la internet sau încercați alți reactanți."
    }
}
