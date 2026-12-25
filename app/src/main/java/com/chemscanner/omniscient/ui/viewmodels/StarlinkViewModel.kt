package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.StarlinkMeshStatus
import com.chemscanner.omniscient.marrow.services.StarlinkMeshService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StarlinkUiState(
    val mesh: StarlinkMeshStatus = StarlinkMeshStatus(),
    val statusText: String = "Sincronizare SpaceX/CelesTrak...",
    val isRefreshing: Boolean = false
)

@HiltViewModel
class StarlinkViewModel @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val starlinkService: StarlinkMeshService
) : ViewModel() {

    private val _uiState = MutableStateFlow(StarlinkUiState())
    val uiState: StateFlow<StarlinkUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                globalKnowledge.starlinkMesh,
                globalKnowledge.worldMeshStatus
            ) { mesh, status ->
                mesh to status
            }.collect { (mesh, status) ->
                _uiState.update { it.copy(mesh = mesh, statusText = status) }
            }
        }
    }

    fun refreshNow() {
        if (_uiState.value.isRefreshing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            try {
                starlinkService.refreshNow()
            } finally {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }
}
