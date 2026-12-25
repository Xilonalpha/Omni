package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.BlackHoleRepository
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import com.chemscanner.omniscient.marrow.utils.XilonProfManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * BLACK HOLE DYNAMICS — Real Schwarzschild General Relativity Calculator.
 * Removes fake biometric entanglement & slider TTS spam; both stellar mass (M☉)
 * and observer orbital distance (r / r_s) are directly controlled by the user.
 */
@HiltViewModel
class BlackHoleViewModel @Inject constructor(
    private val repository: BlackHoleRepository,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val geminiService: GeminiService,
    private val ttsService: TextToSpeechService,
    private val blockchainNotary: BlockchainNotaryService,
    private val xilonProf: XilonProfManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(BlackHoleUiState())
    val uiState: StateFlow<BlackHoleUiState> = _uiState.asStateFlow()

    init {
        recompute(massSolar = 10.0, distanceRatioRs = 3.5)
    }

    private fun recompute(massSolar: Double, distanceRatioRs: Double) {
        val metrics = repository.calculateMetrics(massSolar)
        val observer = repository.calculateTimeDilation(massSolar, distanceRatioRs)
        _uiState.update {
            it.copy(
                metrics = metrics,
                observer = observer,
                currentMass = massSolar,
                distanceRatioRs = distanceRatioRs,
                currentDistanceKm = observer.rKm,
                timeDilation = observer.dilationFactor
            )
        }
    }

    fun updateMass(newMass: Double) {
        val clamped = newMass.coerceIn(1.0, 100.0)
        recompute(clamped, _uiState.value.distanceRatioRs)
    }

    fun updateDistanceRatio(newRatioRs: Double) {
        val clamped = newRatioRs.coerceIn(1.05, 20.0)
        recompute(_uiState.value.currentMass, clamped)
    }

    fun requestAiDeepAnalysis() {
        val state = _uiState.value
        val metrics = state.metrics ?: return
        val obs = state.observer ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isAiAnalyzing = true) }

            val prompt = """
                [ANALIZĂ RELATIVITATE GENERALĂ — GAURĂ NEAGRĂ SCHWARZSCHILD]
                Masă: ${"%.1f".format(state.currentMass)} M☉
                Rază Schwarzschild r_s: ${"%.2f".format(metrics.schwarzschildRadiusKm)} km
                Sferă Fotonică (1.5 r_s): ${"%.2f".format(metrics.photonSphereKm)} km | ISCO (3 r_s): ${"%.2f".format(metrics.iscoKm)} km
                Temperatură Hawking: ${"%.3E".format(metrics.hawkingTemperatureK)} K
                Distanță observator: ${"%.2f".format(obs.distanceRatioRs)} r_s (${"%.2f".format(obs.rKm)} km)
                Factor dilatare temporală (dτ/dt): ${"%.5f".format(obs.dilationFactor)}
                Viteză de evadare: ${"%.3f".format(obs.escapeVelocityFractionC)} c
                Accelerație mareică pe 1 m: ${"%.2E".format(obs.tidalAccelerationGPerMeter)} g
                Regim: ${obs.orbitalRegime}

                Oferă o analiză astrofizică riguroasă în limba română explicând ce simte un observator la această distanță față de orizontul evenimentelor (dilatarea timpului, redshift gravitațional, forțe mareice și stabilitate orbitală).
            """.trimIndent()

            try {
                val analysis = geminiService.generateContent(prompt, "ANA - FIZICIAN RELATIVIST")
                val isError = analysis.startsWith("Eroare", ignoreCase = true) ||
                    analysis.startsWith("Error", ignoreCase = true) ||
                    analysis.contains("API Key", ignoreCase = true)

                _uiState.update { it.copy(aiAnalysis = analysis, isAiAnalyzing = false) }

                if (!isError) {
                    val blockHash = blockchainNotary.notarizeDiscovery(
                        "SINGULARITY_ANALYSIS",
                        "Mass:${"%.1f".format(state.currentMass)}Msun|r:${"%.2f".format(obs.distanceRatioRs)}rs|Dilation:${"%.4f".format(obs.dilationFactor)}"
                    )
                    xilonProf.recordDiscovery("BLACK_HOLE_LAB", "Mass ${"%.1f".format(state.currentMass)} Msun | Sealed: ${blockHash.take(8)}", 4)
                    globalKnowledge.logEvent("BLACK_HOLE", "Relativistic analysis for ${"%.1f".format(state.currentMass)} M☉ @ ${"%.2f".format(obs.distanceRatioRs)} r_s", 3)
                    ttsService.speak("Analiză relativistă finalizată.")
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAiAnalyzing = false,
                        aiAnalysis = "Eroare comunicare AI: ${e.message ?: "necunoscută"}"
                    )
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        ttsService.stop()
    }
}

data class BlackHoleUiState(
    val metrics: BlackHoleRepository.BlackHoleMetrics? = null,
    val observer: BlackHoleRepository.TimeDilationResult? = null,
    val currentMass: Double = 10.0,
    val distanceRatioRs: Double = 3.5,
    val currentDistanceKm: Double = 0.0,
    val timeDilation: Double = 1.0,
    val aiAnalysis: String? = null,
    val isAiAnalyzing: Boolean = false
)
