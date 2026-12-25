package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.data.models.ChemicalEntity
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.MainRepository
import com.chemscanner.omniscient.marrow.services.MoleculeRenderService
import com.chemscanner.omniscient.marrow.services.ReactionSimulator
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class VirtualLabUiState(
    val isSimulating: Boolean = false,
    val result: String? = null,
    val availableChemicals: List<String> = emptyList(),
    val pendingArScenario: List<String> = emptyList()
)

@HiltViewModel
class VirtualLabViewModel @Inject constructor(
    private val mainRepository: MainRepository,
    private val reactionSimulator: ReactionSimulator,
    private val ttsService: TextToSpeechService,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val renderService: MoleculeRenderService
) : ViewModel() {

    private val _uiState = MutableStateFlow(VirtualLabUiState())
    val uiState: StateFlow<VirtualLabUiState> = _uiState.asStateFlow()

    init {
        loadChemicals()
    }

    private fun loadChemicals() {
        viewModelScope.launch {
            val scans = mainRepository.getAllScansSortedByDateDesc()
            val names = scans.map { it.chemicalName }.filter { it.isNotBlank() }.distinct()
            _uiState.update { it.copy(availableChemicals = names) }
        }
    }

    fun simulateReaction(a: String, b: String) {
        val r1 = a.trim()
        val r2 = b.trim()
        if (r1.isBlank() || r2.isBlank() || _uiState.value.isSimulating) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSimulating = true, result = null) }
            val reactionResult = reactionSimulator.simulateReaction(r1, r2)

            val entity = ChemicalEntity(name = "$r1 + $r2", smiles = "")
            val arScenario = renderService.generateArScenarioForChemical(entity)

            _uiState.update {
                it.copy(
                    isSimulating = false,
                    result = reactionResult,
                    pendingArScenario = arScenario
                )
            }

            globalKnowledge.logEvent("VIRTUAL_LAB", "Simulare chimică finalizată: $r1 + $r2", 3)
            ttsService.speak("Simularea reacției chimice a fost finalizată.")
        }
    }

    fun speakResult() {
        _uiState.value.result?.let { ttsService.speak(it) }
    }
}
