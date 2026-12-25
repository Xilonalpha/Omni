package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.SystemEvent
import com.chemscanner.omniscient.marrow.services.CernDataService
import com.chemscanner.omniscient.marrow.services.CernOpenDataRecord
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CernUiState(
    val lhcStatus: String = "Standby (apăsați START LHC LINK)",
    val beamEnergy: Double = 0.0,
    val isStableBeams: Boolean = false,
    val isVistarsReachable: Boolean = false,
    val openDataTotalCount: Int = 0,
    val openDataRecords: List<CernOpenDataRecord> = emptyList(),
    val manualAnalysisReport: String? = null,
    val isAnalyzing: Boolean = false,
    val events: List<SystemEvent> = emptyList(),
    val isMonitoring: Boolean = false
)

@HiltViewModel
class CernViewModel @Inject constructor(
    private val cernService: CernDataService,
    private val globalKnowledge: GlobalKnowledgeRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(CernUiState())
    val uiState: StateFlow<CernUiState> = _uiState.asStateFlow()

    init {
        observeCernState()
    }

    private fun observeCernState() {
        viewModelScope.launch {
            globalKnowledge.serviceState.collectLatest { state ->
                _uiState.update { it.copy(isMonitoring = state.isCernActive) }
                if (state.isCernActive) {
                    cernService.startMonitoring()
                }
            }
        }

        viewModelScope.launch {
            cernService.liveTelemetry.collectLatest { telemetry ->
                _uiState.update {
                    it.copy(
                        lhcStatus = telemetry.statusText,
                        beamEnergy = telemetry.beamEnergyTev,
                        isStableBeams = telemetry.isStableBeams,
                        isVistarsReachable = telemetry.isVistarsReachable,
                        openDataTotalCount = telemetry.openDataCount,
                        openDataRecords = telemetry.openDataRecords
                    )
                }
            }
        }

        viewModelScope.launch {
            globalKnowledge.events.collectLatest { allEvents ->
                val cernEvents = allEvents.filter { it.module.contains("CERN") || it.module.contains("LHC") }
                _uiState.update { it.copy(events = cernEvents.takeLast(15).reversed()) }
            }
        }
    }

    fun toggleMonitoring(active: Boolean) {
        globalKnowledge.updateCernActive(active)
        if (active) {
            cernService.startMonitoring()
        } else {
            cernService.stopMonitoring()
        }
        _uiState.update { it.copy(isMonitoring = active) }
    }

    fun runManualAnalysis() {
        if (_uiState.value.isAnalyzing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzing = true) }
            val result = cernService.analyzeCollisionData()
            _uiState.update {
                it.copy(
                    isAnalyzing = false,
                    manualAnalysisReport = result.ifBlank { "Analiza AI nu a returnat niciun text." }
                )
            }
        }
    }
}
