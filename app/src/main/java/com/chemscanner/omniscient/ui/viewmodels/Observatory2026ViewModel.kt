package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.services.FreeAiEngine
import com.chemscanner.omniscient.marrow.services.Observatory2026Service
import com.chemscanner.omniscient.marrow.services.Observatory2026Snapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ObservatoryTab(val title: String) {
    ROMAN_2026("Roman 2026"),
    LIGO_WAVES("LIGO Live"),
    SATELLITES_2026("Sateliți 2026")
}

data class Observatory2026UiState(
    val selectedTab: ObservatoryTab = ObservatoryTab.ROMAN_2026,
    val isLoading: Boolean = true,
    val snapshot: Observatory2026Snapshot = Observatory2026Snapshot(),
    val isAnalyzingWithAi: Boolean = false,
    val aiAnalysisTitle: String? = null,
    val aiAnalysisBody: String? = null,
    val aiProviderUsed: String = ""
)

@HiltViewModel
class Observatory2026ViewModel @Inject constructor(
    private val observatoryService: Observatory2026Service,
    private val freeAiEngine: FreeAiEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(Observatory2026UiState())
    val uiState: StateFlow<Observatory2026UiState> = _uiState.asStateFlow()

    init {
        refreshLiveTelemetry()
    }

    fun selectTab(tab: ObservatoryTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun refreshLiveTelemetry() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val data = observatoryService.fetchAllReal2026Data()
            _uiState.update { it.copy(isLoading = false, snapshot = data) }
        }
    }

    fun analyzeRealTelemetryWithAi(title: String, realDataContext: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAnalyzingWithAi = true,
                    aiAnalysisTitle = title,
                    aiAnalysisBody = null
                )
            }
            val prompt = """
                Analizează științific, clar și concis în limba română următoarele date REALE preluate direct din arhivele publice oficiale (nu inventa cifre suplimentare):
                Titlu: $title
                Date reale: $realDataContext
            """.trimIndent()

            val response = freeAiEngine.generateText(prompt)
            _uiState.update {
                it.copy(
                    isAnalyzingWithAi = false,
                    aiAnalysisBody = response,
                    aiProviderUsed = freeAiEngine.activeProviderLabel.value
                )
            }
        }
    }

    fun dismissAiAnalysis() {
        _uiState.update { it.copy(aiAnalysisTitle = null, aiAnalysisBody = null, isAnalyzingWithAi = false) }
    }
}
