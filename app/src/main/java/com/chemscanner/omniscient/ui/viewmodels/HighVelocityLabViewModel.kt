package com.chemscanner.omniscient.ui.viewmodels

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.cosh
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tanh

data class VehicleState(
    val position: Offset = Offset(0f, 0f),
    val velocityKmS: Double = 0.0,
    val betaC: Double = 0.0,
    val heading: Float = 0f,
    val properAccelG: Float = 1.0f,
    val lorentzFactor: Double = 1.0,
    val dopplerBlueshift: Double = 1.0,
    val kineticEnergyMjPerKg: Double = 0.0
)

data class HighVelocityUiState(
    val vehicle: VehicleState = VehicleState(),
    val isEngineActive: Boolean = false,
    val properTimeDays: Double = 0.0,
    val earthTimeDays: Double = 0.0,
    val distanceTraveledLy: Double = 0.0,
    val timeCompressionLabel: String = "1 lună proprie / secundă",
    val daysPerRealSecond: Double = 30.0,
    val statusReport: String = "Simulator Relativitate Restrânsă (mișcare hiperbolică la accelerație proprie constantă)."
)

/**
 * RELATIVISTIC KINEMATICS LAB (Exact Special Relativity Hyperbolic Motion).
 * Uses exact constant proper acceleration a_0 equations:
 *   rapidity phi = (a_0 * tau) / c
 *   v / c = tanh(phi),  gamma = cosh(phi)
 *   t_Earth = (c / a_0) * sinh(phi)
 *   x = (c^2 / a_0) * (cosh(phi) - 1)
 * Replaces the broken 190,000c distance formula and fake phone-vibration acceleration penalty.
 */
@HiltViewModel
class HighVelocityLabViewModel @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService,
    private val notary: BlockchainNotaryService
) : ViewModel() {

    private val _uiState = MutableStateFlow(HighVelocityUiState())
    val uiState: StateFlow<HighVelocityUiState> = _uiState.asStateFlow()

    private var physicsJob: Job? = null

    private val cMetersSec = 299_792_458.0
    private val cKmSec = 299_792.458
    private val gMetersSec2 = 9.80665
    private val secondsPerDay = 86_400.0
    private val lightYearMeters = 9.4607304725808e15

    fun setProperAccelerationG(accelG: Float) {
        val clamped = accelG.coerceIn(0.5f, 10.0f)
        _uiState.update { state ->
            recomputeFromProperTime(
                state.copy(vehicle = state.vehicle.copy(properAccelG = clamped)),
                state.properTimeDays
            )
        }
    }

    fun setTimeScale(daysPerSec: Double, label: String) {
        _uiState.update { it.copy(daysPerRealSecond = daysPerSec, timeCompressionLabel = label) }
    }

    fun resetSimulation() {
        physicsJob?.cancel()
        _uiState.update { state ->
            state.copy(
                isEngineActive = false,
                properTimeDays = 0.0,
                earthTimeDays = 0.0,
                distanceTraveledLy = 0.0,
                vehicle = state.vehicle.copy(
                    velocityKmS = 0.0,
                    betaC = 0.0,
                    lorentzFactor = 1.0,
                    dopplerBlueshift = 1.0,
                    kineticEnergyMjPerKg = 0.0
                ),
                statusReport = "Simulare resetată la τ = 0."
            )
        }
    }

    fun toggleEngine() {
        val newState = !_uiState.value.isEngineActive
        _uiState.update { it.copy(isEngineActive = newState) }

        if (newState) {
            startPhysicsEngine()
        } else {
            physicsJob?.cancel()
            notarizeFlight()
        }
    }

    private fun startPhysicsEngine() {
        physicsJob?.cancel()
        physicsJob = viewModelScope.launch {
            val dtRealSec = 0.05 // 20 Hz clean update loop
            while (isActive && _uiState.value.isEngineActive) {
                delay(50L)
                _uiState.update { state ->
                    val newProperDays = (state.properTimeDays + state.daysPerRealSecond * dtRealSec)
                        .coerceAtMost(3650.0) // cap at 10 proper years to avoid cosh overflow
                    recomputeFromProperTime(state, newProperDays)
                }
            }
        }
    }

    private fun recomputeFromProperTime(state: HighVelocityUiState, properDays: Double): HighVelocityUiState {
        val a0 = state.vehicle.properAccelG.toDouble() * gMetersSec2
        val tauSec = properDays * secondsPerDay
        val phi = ((a0 * tauSec) / cMetersSec).coerceIn(0.0, 14.0)

        val beta = tanh(phi)
        val gamma = cosh(phi)
        val velKmS = beta * cKmSec
        val earthTimeSec = (cMetersSec / a0) * sinh(phi)
        val distMeters = (cMetersSec * cMetersSec / a0) * (cosh(phi) - 1.0)
        val distLy = distMeters / lightYearMeters
        val doppler = sqrt((1.0 + beta) / (1.0 - beta).coerceAtLeast(1e-12))
        val keMjPerKg = ((gamma - 1.0) * cMetersSec * cMetersSec) / 1e6

        val report = when {
            beta < 0.1 -> "Regim clasic / sub-relativist (β = ${"%.3f".format(beta)} c)"
            gamma < 2.0 -> "Regim relativist moderat (γ = ${"%.3f".format(gamma)})"
            else -> "Regim ultra-relativist: 1 zi la bord = ${"%.2f".format(gamma)} zile pe Terra"
        }

        return state.copy(
            properTimeDays = properDays,
            earthTimeDays = earthTimeSec / secondsPerDay,
            distanceTraveledLy = distLy,
            vehicle = state.vehicle.copy(
                velocityKmS = velKmS,
                betaC = beta,
                lorentzFactor = gamma,
                dopplerBlueshift = doppler,
                kineticEnergyMjPerKg = keMjPerKg
            ),
            statusReport = report
        )
    }

    private fun notarizeFlight() {
        val state = _uiState.value
        if (state.properTimeDays <= 0.0) return
        viewModelScope.launch {
            val summary = "Relativistic run: v=${"%.4f".format(state.vehicle.betaC)}c | γ=${"%.3f".format(state.vehicle.lorentzFactor)} | d=${"%.3f".format(state.distanceTraveledLy)} ly"
            notary.notarizeDiscovery("VELOCITY_LOG", summary)
            globalKnowledge.logEvent("VELOCITY", summary, 3)
        }
    }

    fun applySteering(delta: Float) {
        _uiState.update { it.copy(vehicle = it.vehicle.copy(heading = (it.vehicle.heading + delta) % 360f)) }
    }

    override fun onCleared() {
        super.onCleared()
        physicsJob?.cancel()
        ttsService.stop()
    }
}
