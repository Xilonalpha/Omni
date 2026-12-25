package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow

data class StellarTarget(
    val name: String,
    val distanceLy: Double,
    val catalogRef: String
)

data class WarpUiState(
    val targets: List<StellarTarget> = emptyList(),
    val selectedTarget: StellarTarget? = null,
    val velocityMultipleC: Float = 1.0f, // 0.1 c .. 10.0 c (coordinate bubble velocity)
    val bubbleRadiusMeters: Float = 50f, // 10 m .. 200 m
    val wallThicknessMeters: Float = 5f, // 0.5 m .. 20 m
    val isFieldActive: Boolean = false,
    val negativeEnergyJoules: Double = 0.0,
    val equivalentJupiterMasses: Double = 0.0,
    val coordinateTravelDays: Double = 0.0,
    val isAnalyzingAi: Boolean = false,
    val flightLog: String? = null
)

/**
 * THEORETICAL ALCUBIERRE METRIC SIMULATOR (General Relativity — Alcubierre 1994 / Pfenning & Ford 1997).
 * Explicitly models the theoretical spacetime metric & negative exotic energy requirements;
 * removes fake RA-as-lightyears, fake magnetometer "quantum vacuum", Star Trek Cochrane ^3.33,
 * and fake antimatter drain.
 */
@HiltViewModel
class WarpDriveViewModel @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val geminiService: GeminiService,
    private val ttsService: TextToSpeechService,
    private val notary: BlockchainNotaryService
) : ViewModel() {

    private val _uiState = MutableStateFlow(WarpUiState())
    val uiState: StateFlow<WarpUiState> = _uiState.asStateFlow()

    // Verified Hipparcos / Gaia DR3 stellar distances
    private val verifiedStars = listOf(
        StellarTarget("Proxima Centauri", 4.2465, "Gaia DR3"),
        StellarTarget("Barnard's Star", 5.9629, "Gaia DR3"),
        StellarTarget("Sirius A", 8.60, "Hipparcos"),
        StellarTarget("Vega", 25.04, "Hipparcos"),
        StellarTarget("TRAPPIST-1", 40.66, "Gaia DR3")
    )

    init {
        _uiState.update { it.copy(targets = verifiedStars, selectedTarget = verifiedStars.first()) }
        recomputeMetric()
    }

    fun selectTarget(target: StellarTarget) {
        _uiState.update { it.copy(selectedTarget = target) }
        recomputeMetric()
    }

    fun setVelocityC(vOverC: Float) {
        _uiState.update { it.copy(velocityMultipleC = vOverC.coerceIn(0.1f, 10.0f)) }
        recomputeMetric()
    }

    fun setBubbleRadius(radiusM: Float) {
        _uiState.update { it.copy(bubbleRadiusMeters = radiusM.coerceIn(10f, 200f)) }
        recomputeMetric()
    }

    fun setWallThickness(deltaM: Float) {
        _uiState.update { it.copy(wallThicknessMeters = deltaM.coerceIn(0.5f, 20f)) }
        recomputeMetric()
    }

    fun toggleWarpField() {
        _uiState.update { it.copy(isFieldActive = !it.isFieldActive) }
    }

    /**
     * Pfenning & Ford (1997) / Alcubierre (1994) negative energy magnitude estimate:
     * |E_neg| ≈ (c^4 / (12 * G)) * (v_s / c)^2 * (R^2 / Delta)
     * (shown in Joules and equivalent Jupiter masses M_J * c^2 where M_J = 1.898e27 kg).
     */
    private fun recomputeMetric() {
        val s = _uiState.value
        val target = s.selectedTarget ?: return
        val c = 299792458.0
        val g = 6.67430e-11
        val mJupiter = 1.89813e27

        val vRatio = s.velocityMultipleC.toDouble()
        val r = s.bubbleRadiusMeters.toDouble()
        val delta = s.wallThicknessMeters.toDouble().coerceAtLeast(0.5)

        val energyNegJ = -((c.pow(4.0) / (12.0 * g)) * vRatio.pow(2.0) * (r.pow(2.0) / delta))
        val equivMassKg = abs(energyNegJ) / c.pow(2.0)
        val equivJupiters = equivMassKg / mJupiter
        val travelDays = (target.distanceLy / vRatio) * 365.25

        _uiState.update {
            it.copy(
                negativeEnergyJoules = energyNegJ,
                equivalentJupiterMasses = equivJupiters,
                coordinateTravelDays = travelDays
            )
        }
    }

    fun performMetricAnalysis() {
        val s = _uiState.value
        val target = s.selectedTarget ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzingAi = true) }

            val prompt = """
                [SIMULATOR TEORETIC METRICA ALCUBIERRE (RELATIVITATE GENERALĂ 1994)]
                Țintă stelară (Gaia/Hipparcos): ${target.name} (${"%.2f".format(target.distanceLy)} ani-lumină)
                Viteză coordonată bulă: ${"%.2f".format(s.velocityMultipleC)} c | Timp coordonată: ${"%.1f".format(s.coordinateTravelDays)} zile
                Rază bulă R = ${s.bubbleRadiusMeters.toInt()} m | Grosime perete Δ = ${"%.1f".format(s.wallThicknessMeters)} m
                Energie negativă estimată (Pfenning-Ford): ${"%.2E".format(s.negativeEnergyJoules)} J (~${"%.2E".format(s.equivalentJupiterMasses)} mase Jupiter)

                Explică riguros științific în limba română (specificând clar că este un model teoretic în Relativitatea Generală, nerealizat fizic): de ce apare necesitatea materiei exotice cu densitate negativă de energie (încălcarea condiției slabe de energie), cum influențează grosimea peretelui Δ energia și care sunt limitele cuantice (inegalitățile cuantice Ford-Roman).
            """.trimIndent()

            try {
                val analysis = geminiService.generateContent(prompt, "ANA - FIZICĂ TEORETICĂ")
                val isError = analysis.startsWith("Eroare", ignoreCase = true) ||
                    analysis.startsWith("Error", ignoreCase = true) ||
                    analysis.contains("API Key", ignoreCase = true)
                _uiState.update { it.copy(isAnalyzingAi = false, flightLog = analysis) }
                if (!isError) {
                    notary.notarizeDiscovery(
                        "ALCUBIERRE_MODEL",
                        "Target:${target.name}|v:${"%.2f".format(s.velocityMultipleC)}c|R:${s.bubbleRadiusMeters.toInt()}m"
                    )
                    globalKnowledge.logEvent("WARP_MODEL", "Alcubierre metric evaluated for ${target.name} @ ${"%.2f".format(s.velocityMultipleC)}c", 2)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzingAi = false,
                        flightLog = "Eroare comunicare AI: ${e.message ?: "necunoscută"}"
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
