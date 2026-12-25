package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.SystemEvent
import com.chemscanner.omniscient.marrow.services.MarsRoverService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MarsRoverUiState(
    val latestRoverImages: List<RoverPhoto> = emptyList(),
    val activeRovers: List<String> = listOf("Curiosity", "Perseverance"),
    val lastSyncTime: Long = 0,
    val isSyncing: Boolean = false,
    val martianEvents: List<SystemEvent> = emptyList()
)

data class RoverPhoto(
    val roverName: String,
    val imgUrl: String,
    val sol: Int,
    val earthDate: String,
    val hash: String = ""
)

@HiltViewModel
class MarsRoverViewModel @Inject constructor(
    private val marsRoverService: MarsRoverService,
    private val globalKnowledge: GlobalKnowledgeRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MarsRoverUiState())
    val uiState: StateFlow<MarsRoverUiState> = _uiState.asStateFlow()

    init {
        observeRoverPhotos()
        observeMartianTelemetry()
        triggerManualSync()
    }

    private fun observeRoverPhotos() {
        viewModelScope.launch {
            marsRoverService.photos.collectLatest { records ->
                val mapped = records.map { rec ->
                    RoverPhoto(
                        roverName = rec.roverName,
                        imgUrl = rec.imgUrl,
                        sol = rec.sol,
                        earthDate = rec.earthDate,
                        hash = rec.hash
                    )
                }
                _uiState.update { state ->
                    state.copy(
                        latestRoverImages = mapped,
                        lastSyncTime = if (mapped.isNotEmpty()) System.currentTimeMillis() else state.lastSyncTime
                    )
                }
            }
        }
    }

    private fun observeMartianTelemetry() {
        viewModelScope.launch {
            globalKnowledge.events.collectLatest { allEvents ->
                val marsEvents = allEvents.filter { it.module == "MARS_ROVER" || it.module == "MARTIAN_VISION" }
                _uiState.update { state ->
                    state.copy(martianEvents = marsEvents.reversed())
                }
            }
        }
    }

    fun triggerManualSync() {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            try {
                marsRoverService.syncNow()
            } finally {
                _uiState.update { it.copy(isSyncing = false, lastSyncTime = System.currentTimeMillis()) }
            }
        }
    }
}
