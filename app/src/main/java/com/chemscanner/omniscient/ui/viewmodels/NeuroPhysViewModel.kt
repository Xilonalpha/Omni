package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.NeuroPhysRepository
import com.chemscanner.omniscient.marrow.services.HapticFeedbackService
import com.chemscanner.omniscient.marrow.services.NeuroSensorService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.sqrt

@HiltViewModel
class NeuroPhysViewModel @Inject constructor(
    private val neuroPhysRepository: NeuroPhysRepository,
    private val neuroSensorService: NeuroSensorService,
    private val hapticService: HapticFeedbackService,
    private val globalKnowledge: GlobalKnowledgeRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(NeuroPhysUiState())
    val uiState: StateFlow<NeuroPhysUiState> = _uiState.asStateFlow()

    private var wasCentered = false
    private var lastSteadinessTickMs = 0L

    init {
        loadScenarios()
        startSensorMonitoring()
    }

    private fun loadScenarios() {
        val scenarios = neuroPhysRepository.getScenarios()
        _uiState.update { it.copy(scenarios = scenarios, currentScenario = scenarios.firstOrNull()) }
    }

    fun resumeSensors() {
        neuroSensorService.startMonitoring()
    }

    fun pauseSensors() {
        neuroSensorService.stopMonitoring()
    }

    private fun startSensorMonitoring() {
        neuroSensorService.startMonitoring()
        viewModelScope.launch {
            neuroSensorService.getBrainWaveStream().collectLatest { state ->
                val history = (_uiState.value.tremorHistory + state.tremorRmsMs2).takeLast(60)
                val peak = maxOf(_uiState.value.peakTremorMs2, state.tremorRmsMs2)

                // Real 2D tilt ball displacement mapped to dp (-90..+90 dp)
                val ballX = (state.commandX * 90f).coerceIn(-90f, 90f)
                val ballY = (state.commandY * 90f).coerceIn(-90f, 90f)
                val distFromCenter = sqrt(ballX * ballX + ballY * ballY)
                val isCentered = distFromCenter < 18f

                if (isCentered && !wasCentered) {
                    hapticService.lightTick()
                }
                wasCentered = isCentered

                // Real steadiness hold test (RMS < 0.25 m/s²)
                val now = System.currentTimeMillis()
                val dtSec = if (lastSteadinessTickMs == 0L) 0.05f else ((now - lastSteadinessTickMs) / 1000f).coerceIn(0f, 0.2f)
                lastSteadinessTickMs = now

                val isSteady = state.tremorRmsMs2 < 0.25f && state.gyroMagnitudeRadS < 0.20f
                val prevHold = _uiState.value.steadinessHoldSec
                val newHold = if (isSteady) prevHold + dtSec else (prevHold - dtSec * 1.5f).coerceAtLeast(0f)
                val bestHold = maxOf(_uiState.value.bestHoldSec, newHold)
                val charge = (newHold / 10f).coerceIn(0f, 1f)

                if (charge >= 1.0f && _uiState.value.mentalEnergyCharge < 1.0f) {
                    hapticService.heavyImpact()
                    globalKnowledge.logEvent(
                        "IMU_LAB",
                        "Test stabilitate complet (10s sub 0.25 m/s² RMS).",
                        importance = 3
                    )
                }

                _uiState.update {
                    it.copy(
                        brainWaveState = state,
                        objectPositionX = ballX,
                        objectPositionY = ballY,
                        isMentalControlActive = isCentered,
                        mentalEnergyCharge = charge,
                        steadinessHoldSec = newHold,
                        bestHoldSec = bestHold,
                        tremorHistory = history,
                        peakTremorMs2 = peak
                    )
                }
            }
        }
    }

    fun selectScenario(scenario: NeuroPhysRepository.NeuroScenario) {
        _uiState.update {
            it.copy(
                currentScenario = scenario,
                mentalEnergyCharge = 0f,
                steadinessHoldSec = 0f,
                peakTremorMs2 = 0f
            )
        }
        hapticService.lightTick()
    }

    fun resetPeak() {
        _uiState.update { it.copy(peakTremorMs2 = 0f, steadinessHoldSec = 0f, bestHoldSec = 0f, mentalEnergyCharge = 0f) }
    }

    override fun onCleared() {
        neuroSensorService.stopMonitoring()
        super.onCleared()
    }
}

data class NeuroPhysUiState(
    val scenarios: List<NeuroPhysRepository.NeuroScenario> = emptyList(),
    val currentScenario: NeuroPhysRepository.NeuroScenario? = null,
    val brainWaveState: NeuroSensorService.BrainWaveState? = null,
    val objectPositionX: Float = 0f,
    val objectPositionY: Float = 0f,
    val isMentalControlActive: Boolean = false,
    val mentalEnergyCharge: Float = 0f,
    val steadinessHoldSec: Float = 0f,
    val bestHoldSec: Float = 0f,
    val tremorHistory: List<Float> = emptyList(),
    val peakTremorMs2: Float = 0f
)
