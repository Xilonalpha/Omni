package com.chemscanner.omniscient.ui.viewmodels

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.services.GeminiService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.hypot

data class NanoSurgicalBot(val id: Int, val normPos: Offset)
data class Pathogen(val id: Int, val normPos: Offset, val type: String, val label: String)

data class BioDigitalSurgeonUiState(
    val nanobots: List<NanoSurgicalBot> = emptyList(),
    val pathogens: List<Pathogen> = emptyList(),
    val neutralizedCount: Int = 0,
    val totalInitialPathogens: Int = 6,
    val cellIntegrity: Float = 0.40f,
    val isOperationActive: Boolean = false,
    val isGeneratingReport: Boolean = false,
    val aiMedicalReport: String? = null
)

/**
 * EDUCATIONAL IMMUNOLOGY & CELLULAR DEFENSE SIMULATION VIEWMODEL.
 * Uses normalized (0..1, 0..1) viewport coordinates for exact tap-to-target alignment.
 * Contains ZERO fake heart-rate sensors or fabricated patient medical diagnostics.
 */
@HiltViewModel
class BioDigitalSurgeonViewModel @Inject constructor(
    private val geminiService: GeminiService
) : ViewModel() {

    private val _uiState = MutableStateFlow(BioDigitalSurgeonUiState())
    val uiState: StateFlow<BioDigitalSurgeonUiState> = _uiState.asStateFlow()

    init {
        resetSimulation()
    }

    fun resetSimulation() {
        val targets = listOf(
            Pathogen(1, Offset(0.22f, 0.28f), "VIRUS", "Virion ARN"),
            Pathogen(2, Offset(0.76f, 0.24f), "BACTERIA", "Staphylococcus"),
            Pathogen(3, Offset(0.50f, 0.44f), "VIRUS", "Adenovirus"),
            Pathogen(4, Offset(0.26f, 0.68f), "BACTERIA", "E. coli"),
            Pathogen(5, Offset(0.74f, 0.64f), "TUMOR", "Celulă Atipică"),
            Pathogen(6, Offset(0.48f, 0.78f), "VIRUS", "Retrovirus")
        )
        _uiState.update {
            BioDigitalSurgeonUiState(
                pathogens = targets,
                totalInitialPathogens = targets.size,
                cellIntegrity = 0.40f
            )
        }
    }

    /**
     * Dispatches an immune/therapeutic vector directly to the tapped normalized coordinate (0..1, 0..1).
     */
    fun deployNanobots(normOffset: Offset) {
        val clamped = Offset(normOffset.x.coerceIn(0.05f, 0.95f), normOffset.y.coerceIn(0.05f, 0.95f))
        viewModelScope.launch {
            val newBot = NanoSurgicalBot(_uiState.value.nanobots.size + 1, clamped)
            _uiState.update { it.copy(nanobots = (it.nanobots + newBot).takeLast(12), isOperationActive = true) }

            delay(220)

            val current = _uiState.value.pathogens.toMutableList()
            val hit = current.minByOrNull { p ->
                hypot((p.normPos.x - clamped.x).toDouble(), (p.normPos.y - clamped.y).toDouble())
            }
            if (hit != null) {
                val dist = hypot((hit.normPos.x - clamped.x).toDouble(), (hit.normPos.y - clamped.y).toDouble())
                // Accurate hit radius (~16% of viewport)
                if (dist <= 0.16) {
                    current.remove(hit)
                    val neutralized = _uiState.value.totalInitialPathogens - current.size
                    val integrity = (0.40f + 0.60f * (neutralized.toFloat() / _uiState.value.totalInitialPathogens)).coerceIn(0f, 1f)
                    _uiState.update {
                        it.copy(
                            pathogens = current,
                            neutralizedCount = neutralized,
                            cellIntegrity = integrity,
                            isOperationActive = current.isNotEmpty()
                        )
                    }
                    if (current.isEmpty()) {
                        requestEducationalSummary()
                    }
                }
            }
        }
    }

    fun requestEducationalSummary() {
        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingReport = true) }
            val cleared = _uiState.value.neutralizedCount
            val total = _uiState.value.totalInitialPathogens
            val prompt = """
                Ești imunolog și profesor de biologie celulară.
                Într-o simulare educațională de apărare celulară, utilizatorul a neutralizat $cleared/$total ținte (viruși, bacterii și celule atipice).
                Explică scurt în română (3-4 propoziții) cum acționează real în organismul uman macrofagele, limfocitele T citotoxice (CD8+) și nanovectorii lipidici (LNP) folosiți în medicina modernă.
                (Menționează clar că este o explicație educațională, nu un diagnostic medical.)
            """.trimIndent()
            try {
                val report = geminiService.generateContent(prompt, "IMMUNOLOGY EDUCATOR")
                _uiState.update { it.copy(isGeneratingReport = false, aiMedicalReport = report) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isGeneratingReport = false, aiMedicalReport = "Eroare raport AI: ${e.message ?: "verifică rețeaua"}.")
                }
            }
        }
    }
}
