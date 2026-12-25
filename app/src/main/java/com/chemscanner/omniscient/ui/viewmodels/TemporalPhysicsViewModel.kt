package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.TemporalPhysicsRepository
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.HapticFeedbackService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.sqrt

data class TemporalPhysicsUiState(
    val currentVelocityFraction: Double = 0.80,
    val relativisticState: TemporalPhysicsRepository.RelativisticState? = null,
    val twinParadoxResult: TemporalPhysicsRepository.TwinParadoxResult? = null,
    val puzzles: List<TemporalPhysicsRepository.TimeParadoxPuzzle> = emptyList(),
    val muonDilatedLifetimeUs: Double = 2.197,
    val muonMeanFlightKm: Double = 0.0,
    val kineticEnergyPerKgEJ: Double = 0.0,
    val aiExplanation: String? = null,
    val isAiExplaining: Boolean = false
)

/**
 * REAL SPECIAL RELATIVITY & LORENTZ TRANSFORMATION VIEWMODEL.
 * Exact calculations:
 * - γ = 1 / √(1 - β²)
 * - Length contraction L/L₀ = 1/γ
 * - Twin Paradox Δτ = Δt / γ
 * - Atmospheric Muon mean lifetime τ = γ · τ₀ (τ₀ = 2.19698 μs), d = γ · β · c · τ₀
 * - Relativistic kinetic energy per kg: E_k = (γ - 1) c² in Exajoules (10¹⁸ J)
 */
@HiltViewModel
class TemporalPhysicsViewModel @Inject constructor(
    private val repository: TemporalPhysicsRepository,
    private val geminiService: GeminiService,
    private val hapticService: HapticFeedbackService
) : ViewModel() {

    private val _uiState = MutableStateFlow(TemporalPhysicsUiState())
    val uiState: StateFlow<TemporalPhysicsUiState> = _uiState.asStateFlow()

    private var crossedUltraRelativistic = false

    companion object {
        private const val MUON_REST_LIFETIME_US = 2.19698
        private const val C_KM_PER_US = 0.299792458 // km/μs
        private const val C_SQUARED_EJ_PER_KG = 0.08987551787 // c² / 10^18
    }

    init {
        val puzzles = repository.getPuzzles()
        _uiState.update { it.copy(puzzles = puzzles) }
        updateVelocity(0.80)
        calculateTwinParadox(10.0)
    }

    fun updateVelocity(fractionOfC: Double) {
        val beta = fractionOfC.coerceIn(0.0, 0.9999)
        val lorentzState = repository.calculateLorentz(beta)
        val gamma = lorentzState.lorentzFactor
        val muonLifeUs = gamma * MUON_REST_LIFETIME_US
        val muonDistKm = muonLifeUs * beta * C_KM_PER_US
        val kePerKgEj = (gamma - 1.0) * C_SQUARED_EJ_PER_KG

        val nowUltra = beta >= 0.95
        if (nowUltra && !crossedUltraRelativistic) {
            hapticService.lightTick()
        }
        crossedUltraRelativistic = nowUltra

        val currentEarthYears = _uiState.value.twinParadoxResult?.earthYears
        val updatedTwin = currentEarthYears?.let { repository.calculateTwinParadox(beta, it) }

        _uiState.update {
            it.copy(
                currentVelocityFraction = beta,
                relativisticState = lorentzState,
                twinParadoxResult = updatedTwin ?: it.twinParadoxResult,
                muonDilatedLifetimeUs = muonLifeUs,
                muonMeanFlightKm = muonDistKm,
                kineticEnergyPerKgEJ = kePerKgEj
            )
        }
    }

    fun applyTargetGamma(targetGamma: Double) {
        val g = targetGamma.coerceAtLeast(1.0)
        val beta = sqrt(1.0 - 1.0 / (g * g)).coerceIn(0.0, 0.9999)
        hapticService.lightTick()
        updateVelocity(beta)
    }

    fun calculateTwinParadox(earthYears: Double) {
        val safeYears = earthYears.coerceIn(0.01, 1_000_000.0)
        val beta = _uiState.value.currentVelocityFraction.coerceIn(0.0, 0.9999)
        val result = repository.calculateTwinParadox(beta, safeYears)
        _uiState.update { it.copy(twinParadoxResult = result) }
        hapticService.lightTick()
    }

    fun explainRelativityWithAi(topic: String) {
        val state = _uiState.value.relativisticState ?: repository.calculateLorentz(_uiState.value.currentVelocityFraction)
        val prompt = """
            Explică clar în română (3-4 propoziții tehnice) dilatarea timpului și contracția lungimilor pentru $topic la viteza β = ${"%.4f".format(state.velocityPercentage)}% c (factor Lorentz γ = ${"%.4f".format(state.lorentzFactor)}).
            Include exemplul miuonilor atmosferici (distanță medie de zbor calculată: ${"%.2f".format(_uiState.value.muonMeanFlightKm)} km).
        """.trimIndent()
        _uiState.update { it.copy(isAiExplaining = true) }
        viewModelScope.launch {
            try {
                val explanation = geminiService.generateContent(prompt, "RELATIVITY PHYSICIST")
                _uiState.update { it.copy(aiExplanation = explanation, isAiExplaining = false) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        aiExplanation = "Eroare conectare AI: ${e.message ?: "verifică rețeaua"}.",
                        isAiExplaining = false
                    )
                }
            }
        }
    }
}
