package com.chemscanner.omniscient.ui.viewmodels

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.MicroVerseRepository
import com.chemscanner.omniscient.marrow.services.GeminiService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.hypot

/**
 * REAL CELLULAR MICROSCOPY & ORGANELLE ATLAS VIEWMODEL.
 * Supports switching real biological specimens (Eukaryotic Animal/Plant, Prokaryotic E. coli, RNA Virion),
 * real magnification scale bar, normalized organelle hit-testing, and real AI SEM/TEM analysis.
 */
@HiltViewModel
class MicroVerseViewModel @Inject constructor(
    private val geminiService: GeminiService,
    private val microVerseRepository: MicroVerseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MicroVerseUiState())
    val uiState: StateFlow<MicroVerseUiState> = _uiState.asStateFlow()

    init {
        val structures = microVerseRepository.getCellStructures()
        val first = structures.firstOrNull()
        _uiState.update {
            it.copy(
                cellStructures = structures,
                currentStructure = first,
                selectedOrganelle = first?.organelleSpecs?.firstOrNull()
            )
        }
    }

    fun selectStructure(structure: MicroVerseRepository.CellStructure) {
        val defaultZoom = when (structure.type) {
            MicroVerseRepository.CellType.EUKARYOTIC -> 400f
            MicroVerseRepository.CellType.PROKARYOTIC -> 2000f
            MicroVerseRepository.CellType.VIRUS -> 10000f
        }
        _uiState.update {
            it.copy(
                currentStructure = structure,
                selectedOrganelle = structure.organelleSpecs.firstOrNull(),
                currentZoom = defaultZoom,
                aiCellAnalysis = null,
                probeNormPos = structure.organelleSpecs.firstOrNull()?.let { Offset(it.normX, it.normY) }
                    ?: Offset(0.5f, 0.5f)
            )
        }
    }

    fun selectOrganelle(organelle: MicroVerseRepository.OrganelleSpec) {
        _uiState.update {
            it.copy(
                selectedOrganelle = organelle,
                probeNormPos = Offset(organelle.normX, organelle.normY)
            )
        }
    }

    fun updateZoom(newZoom: Float) {
        _uiState.update { it.copy(currentZoom = newZoom.coerceIn(100f, 20000f)) }
    }

    fun toggleFluorescenceMode() {
        _uiState.update { it.copy(isFluorescenceMode = !it.isFluorescenceMode) }
    }

    fun inspectNormalizedPoint(normX: Float, normY: Float) {
        val structure = _uiState.value.currentStructure ?: return
        val clamped = Offset(normX.coerceIn(0f, 1f), normY.coerceIn(0f, 1f))
        val nearest = structure.organelleSpecs.minByOrNull { spec ->
            hypot((spec.normX - clamped.x).toDouble(), (spec.normY - clamped.y).toDouble())
        }
        _uiState.update {
            it.copy(
                probeNormPos = clamped,
                selectedOrganelle = nearest
            )
        }
    }

    fun analyzeSelectedWithAi() {
        val structure = _uiState.value.currentStructure ?: return
        val organelle = _uiState.value.selectedOrganelle
        val zoom = _uiState.value.currentZoom.toInt()

        val prompt = buildString {
            appendLine("Ești specialist în biologie celulară și microscopie electronică (SEM/TEM).")
            appendLine("Specimen selectat: ${structure.name} (${structure.type}, diametru tipic ${structure.diameterLabel}).")
            if (organelle != null) {
                appendLine("Organit/structură inspectată: ${organelle.name} (dimensiune tipică: ${organelle.typicalSize}).")
            }
            appendLine("Mărire curentă: ${zoom}×.")
            append("Oferă o analiză științifică concisă (3-4 propoziții) în română despre ultrastructura și rolul biochimic al acestui organit.")
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isAiAnalyzing = true) }
            try {
                val analysis = geminiService.generateContent(prompt, "CELL BIOLOGIST")
                _uiState.update { it.copy(isAiAnalyzing = false, aiCellAnalysis = analysis) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAiAnalyzing = false,
                        aiCellAnalysis = "Eroare analiză AI: ${e.message ?: "verifică conexiunea"}."
                    )
                }
            }
        }
    }
}

data class MicroVerseUiState(
    val currentZoom: Float = 400f,
    val isFluorescenceMode: Boolean = false,
    val isAiAnalyzing: Boolean = false,
    val aiCellAnalysis: String? = null,
    val cellStructures: List<MicroVerseRepository.CellStructure> = emptyList(),
    val currentStructure: MicroVerseRepository.CellStructure? = null,
    val selectedOrganelle: MicroVerseRepository.OrganelleSpec? = null,
    val probeNormPos: Offset = Offset(0.5f, 0.46f)
)
