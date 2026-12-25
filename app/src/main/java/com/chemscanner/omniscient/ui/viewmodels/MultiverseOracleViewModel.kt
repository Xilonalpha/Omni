package com.chemscanner.omniscient.ui.viewmodels

import android.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

data class TimelineBranch(
    val id: Int,
    val title: String,
    val description: String,
    val probability: Float,
    val color: Long
)

data class MultiverseOracleUiState(
    val userDecision: String = "",
    val activeTimelines: List<TimelineBranch> = emptyList(),
    val dominantProbability: Float? = null,
    val isCalculating: Boolean = false,
    val aiOracleReport: String? = null,
    val errorMessage: String? = null,
    val statusMessage: String = "Introduceți o decizie pentru a analiza 3 scenarii probabile cu AI."
)

/**
 * MULTIVERSE ORACLE v30.0 (AI SCENARIO & DECISION-TREE ANALYZER).
 * Safe branch/color parsing (no Color.parseColor crashes), normalized probabilities,
 * zero fabricated quantum-coherence numbers.
 */
@HiltViewModel
class MultiverseOracleViewModel @Inject constructor(
    private val geminiService: GeminiService,
    private val ttsService: TextToSpeechService,
    private val notary: BlockchainNotaryService
) : ViewModel() {

    private val _uiState = MutableStateFlow(MultiverseOracleUiState())
    val uiState: StateFlow<MultiverseOracleUiState> = _uiState.asStateFlow()

    private val fallbackPalette = listOf(0xFF00E676L, 0xFF00E5FFL, 0xFFFFB74DL)
    private val hexRegex = Regex("""#([0-9A-Fa-f]{6})""")

    fun onDecisionInput(input: String) {
        _uiState.update { it.copy(userDecision = input, errorMessage = null) }
    }

    fun executeMultiverseScan() {
        val decision = _uiState.value.userDecision.trim()
        if (decision.isBlank() || _uiState.value.isCalculating) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCalculating = true,
                    errorMessage = null,
                    statusMessage = "ANA analizează riscurile, avantajele și 3 scenarii posibile..."
                )
            }

            try {
                val prompt = """
                    Analizează pragmatic și obiectiv următoarea decizie a utilizatorului: "$decision"

                    Generează exact 3 scenarii realiste (Optimist, Realist/Echilibrat, Riscant/Conservator) în limba română.
                    Pe primele 3 linii scrie STRICT formatul (fără markdown, fără numerotare în față):
                    TITLU_SCURT | DESCRIERE_SCURTĂ | PROBABILITATE_0_LA_1 | #RRGGBB

                    Exemplu:
                    Scenariu Optimist | Creștere accelerată cu risc controlat | 0.35 | #00E676

                    Apoi, după o linie goală, oferă o sinteză decizională concretă (4-6 propoziții) cu recomandări practice și factori critici de urmărit.
                """.trimIndent()

                val analysis = geminiService.generateContent(prompt, "ANA - DECISION ARCHITECT")
                if (analysis.isBlank() || analysis.startsWith("Eroare", ignoreCase = true)) {
                    _uiState.update {
                        it.copy(
                            isCalculating = false,
                            errorMessage = analysis.ifBlank { "Serviciul AI nu a returnat niciun răspuns." },
                            statusMessage = "Analiza nu a putut fi finalizată."
                        )
                    }
                    return@launch
                }

                val branches = parseBranchesSafely(analysis)
                val dominant = branches.maxByOrNull { it.probability }?.probability

                _uiState.update {
                    it.copy(
                        activeTimelines = branches,
                        dominantProbability = dominant,
                        isCalculating = false,
                        aiOracleReport = analysis.trim(),
                        statusMessage = if (branches.isNotEmpty()) {
                            "${branches.size} scenarii decizionale generate de AI."
                        } else {
                            "Analiză decizională completă."
                        }
                    )
                }

                notary.notarizeDiscovery(
                    "DECISION_ORACLE",
                    "Decision: ${decision.take(60)} | Branches: ${branches.size}"
                )
                ttsService.speak("Analiza scenariilor decizionale este pregătită.")
            } catch (e: Exception) {
                Timber.e(e, "Multiverse Oracle analysis failed")
                _uiState.update {
                    it.copy(
                        isCalculating = false,
                        errorMessage = "Eroare analiză AI: ${e.message ?: "Verificați conexiunea."}",
                        statusMessage = "Analiza a eșuat."
                    )
                }
            }
        }
    }

    private fun parseBranchesSafely(analysis: String): List<TimelineBranch> {
        val rawParsed = analysis.lines()
            .map { it.trim().trimStart('-', '*', '•') }
            .filter { it.count { ch -> ch == '|' } >= 2 }
            .take(3)
            .mapIndexedNotNull { index, line ->
                val parts = line.split("|").map { it.trim() }
                if (parts.size < 3) return@mapIndexedNotNull null

                val title: String
                val description: String
                val probRaw: String
                val colorRaw: String

                if (parts.size >= 4) {
                    title = parts[0].replace("**", "").ifBlank { "Scenariu ${index + 1}" }
                    description = parts[1].replace("**", "")
                    probRaw = parts[2]
                    colorRaw = parts[3]
                } else {
                    title = "Scenariu ${index + 1}"
                    description = parts[0].replace("**", "")
                    probRaw = parts[1]
                    colorRaw = parts[2]
                }

                val probability = parseProbability(probRaw)
                val color = parseColorSafely(colorRaw, fallbackPalette[index % fallbackPalette.size])
                TimelineBranch(
                    id = index,
                    title = title,
                    description = description,
                    probability = probability,
                    color = color
                )
            }

        if (rawParsed.isEmpty()) return emptyList()

        // Normalize probabilities so they sum cleanly to 1.0
        val total = rawParsed.sumOf { it.probability.toDouble() }.toFloat()
        return if (total > 0f) {
            rawParsed.map { it.copy(probability = (it.probability / total).coerceIn(0.05f, 0.95f)) }
        } else {
            rawParsed
        }
    }

    private fun parseProbability(raw: String): Float {
        val numeric = Regex("""\d+(?:[.,]\d+)?""").find(raw)?.value?.replace(',', '.')?.toFloatOrNull()
            ?: return 0.33f
        val normalized = if (numeric > 1f) numeric / 100f else numeric
        return normalized.coerceIn(0.05f, 1.0f)
    }

    private fun parseColorSafely(raw: String, fallback: Long): Long {
        val hex = hexRegex.find(raw)?.value ?: return fallback
        return try {
            Color.parseColor(hex).toLong() and 0xFFFFFFFFL
        } catch (_: Exception) {
            fallback
        }
    }
}
