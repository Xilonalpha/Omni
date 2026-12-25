package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.CosmicAlert
import com.chemscanner.omniscient.marrow.repository.DsnSignal
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.StarlinkMeshStatus
import com.chemscanner.omniscient.marrow.services.DsnLiveService
import com.chemscanner.omniscient.marrow.services.JamesWebbSpaceTelescopeService
import com.chemscanner.omniscient.marrow.services.StarlinkMeshService
import com.chemscanner.omniscient.marrow.services.VeraRubinAlertService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CelestialUiState(
    val latestCosmicAlert: CosmicAlert? = null,
    val dsnSignals: List<DsnSignal> = emptyList(),
    val starlinkStatus: StarlinkMeshStatus = StarlinkMeshStatus(),
    val lastJwstDiscovery: String = "Apasă comutatorul JWST pentru a prelua observații publice reale din NASA Images API.",
    val isVeraRubinActive: Boolean = false,
    val isDsnActive: Boolean = false,
    val isStarlinkActive: Boolean = false,
    val isJwstActive: Boolean = false
)

@HiltViewModel
class CelestialViewModel @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val veraRubinService: VeraRubinAlertService,
    private val dsnService: DsnLiveService,
    private val starlinkService: StarlinkMeshService,
    private val jwstService: JamesWebbSpaceTelescopeService
) : ViewModel() {

    private val _uiState = MutableStateFlow(CelestialUiState())
    val uiState: StateFlow<CelestialUiState> = _uiState.asStateFlow()

    init {
        observeSpaceTelemetry()
    }

    private fun observeSpaceTelemetry() {
        viewModelScope.launch {
            globalKnowledge.serviceState.collectLatest { state ->
                _uiState.update {
                    it.copy(
                        isVeraRubinActive = state.isVeraRubinActive,
                        isDsnActive = state.isDsnActive,
                        isStarlinkActive = state.isStarlinkActive,
                        isJwstActive = state.isJwstActive
                    )
                }
            }
        }

        viewModelScope.launch {
            globalKnowledge.latestCosmicAlert.collectLatest { alert ->
                if (alert.objectId.isNotBlank() && alert.objectId != "NONE") {
                    _uiState.update { it.copy(latestCosmicAlert = alert) }
                }
            }
        }

        viewModelScope.launch {
            globalKnowledge.dsnSignals.collectLatest { signals ->
                _uiState.update { it.copy(dsnSignals = signals) }
            }
        }

        viewModelScope.launch {
            globalKnowledge.starlinkMesh.collectLatest { mesh ->
                _uiState.update { it.copy(starlinkStatus = mesh) }
            }
        }

        viewModelScope.launch {
            globalKnowledge.events.collectLatest { events ->
                val jwstEvent = events.findLast {
                    it.module.startsWith("JWST", ignoreCase = true) ||
                        it.module == "DEEP_SPACE_VISION"
                }
                jwstEvent?.let { event ->
                    _uiState.update { it.copy(lastJwstDiscovery = event.description) }
                }
            }
        }
    }

    fun toggleVeraRubin(active: Boolean) {
        globalKnowledge.updateVeraRubinActive(active)
        if (active) veraRubinService.startAlertStream() else veraRubinService.stopAlertStream()
    }

    fun toggleDsn(active: Boolean) {
        globalKnowledge.updateDsnActive(active)
        if (active) dsnService.startDsnMonitoring() else dsnService.stopDsnMonitoring()
    }

    fun toggleStarlink(active: Boolean) {
        globalKnowledge.updateStarlinkActive(active)
        if (active) starlinkService.startMeshAnalysis() else starlinkService.stopMeshAnalysis()
    }

    fun toggleJwst(active: Boolean) {
        globalKnowledge.updateJwstActive(active)
        if (active) jwstService.startDeepSpaceSync() else jwstService.stopDeepSpaceSync()
    }
}
