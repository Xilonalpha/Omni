package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.services.FreeAiEngine
import com.chemscanner.omniscient.marrow.services.GgufRuntimeState
import com.chemscanner.omniscient.marrow.services.LocalGgufEngineService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GgufTestUiState(
    val isRunningTest: Boolean = false,
    val lastPrompt: String = "",
    val lastResponse: String? = null,
    val providerUsed: String = ""
)

@HiltViewModel
class LocalGgufCatalogViewModel @Inject constructor(
    private val localGgufEngine: LocalGgufEngineService,
    private val freeAiEngine: FreeAiEngine
) : ViewModel() {

    val runtimeState: StateFlow<GgufRuntimeState> = localGgufEngine.state
    val activeProviderLabel: StateFlow<String> = freeAiEngine.activeProviderLabel

    private val _testState = MutableStateFlow(GgufTestUiState())
    val testState: StateFlow<GgufTestUiState> = _testState.asStateFlow()

    init {
        localGgufEngine.refreshLocalInventory()
    }

    fun downloadModel(modelId: String) = localGgufEngine.downloadModel(modelId)

    fun cancelDownload(modelId: String) = localGgufEngine.cancelDownload(modelId)

    fun deleteModel(modelId: String) = localGgufEngine.deleteModel(modelId)

    fun activateModel(modelId: String) = localGgufEngine.activateModel(modelId, enableTakeover = true)

    fun toggleTakeover(enabled: Boolean) = localGgufEngine.setTakeoverEnabled(enabled)

    fun runTestCommand(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            _testState.update { it.copy(isRunningTest = true, lastPrompt = trimmed, lastResponse = null) }
            val reply = freeAiEngine.generateText(trimmed)
            _testState.update {
                it.copy(
                    isRunningTest = false,
                    lastResponse = reply,
                    providerUsed = freeAiEngine.activeProviderLabel.value
                )
            }
        }
    }
}
