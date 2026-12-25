package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.MainRepository
import com.chemscanner.omniscient.marrow.repository.NeuroBioRepository
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.PdfExportService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/**
 * NEURO-BIO ARCHITECT VIEWMODEL v5.0.
 * Grounded in real cellular neurophysiology models, real Room scan lookups,
 * real SHA-256 local notarization, and real Android PdfDocument A4 export.
 */
@HiltViewModel
class NeuroBioViewModel @Inject constructor(
    private val repository: NeuroBioRepository,
    private val geminiService: GeminiService,
    private val pdfExportService: PdfExportService,
    private val mainRepository: MainRepository,
    private val notary: BlockchainNotaryService
) : ViewModel() {

    private val _uiState = MutableStateFlow(NeuroBioUiState())
    val uiState: StateFlow<NeuroBioUiState> = _uiState.asStateFlow()

    init {
        val models = repository.getNeuronModels()
        val experiments = repository.getExperiments()
        _uiState.update {
            it.copy(
                availableNeurons = models,
                experiments = experiments,
                currentNeuron = models.firstOrNull()
            )
        }
    }

    fun generateNeuralNetwork(request: String) {
        val neuron = _uiState.value.currentNeuron ?: return
        if (request.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isGenerating = true, statusMessage = null) }

            val scans = runCatching { mainRepository.getAllScansSortedByDateDesc() }.getOrDefault(emptyList())
            val matchingNeuro = scans.filter {
                it.chemicalName.contains("Dopamin", true) ||
                    it.chemicalName.contains("Serotonin", true) ||
                    it.chemicalName.contains("Acetylcholin", true) ||
                    it.chemicalName.contains("GABA", true) ||
                    it.chemicalName.contains("Glutamat", true)
            }.map { it.chemicalName }

            val prompt = """
                Ești neurobiolog computațional. Proiectează un model de circuit neuronal realist pentru obiectivul: "$request".
                
                PARAMETRI MODEL SELECTAT:
                - Tip neuron principal: ${neuron.name} (${neuron.type})
                - Regiune anatomică: ${neuron.region}
                - Complexitate dendritică/sinaptică: ${neuron.synapseComplexity}/10
                - Potențial de repaus standard: -70 mV | Prag declanșare: -55 mV
                - Neurotransmițători înregistrați în arhiva locală: ${if (matchingNeuro.isNotEmpty()) matchingNeuro.joinToString(", ") else "Niciunul scanat (folosește glutamat/GABA standard)"}
                
                Include: topologia straturilor, neurotransmițătorii implicați, dinamica plasticității sinaptice (LTP/LTD) și limitările biologice reale.
                Răspunde concis, structurat, în română.
            """.trimIndent()

            try {
                val design = geminiService.generateContent(prompt, "COMPUTATIONAL NEUROBIOLOGIST")
                val signature = notary.notarizeDiscovery("NEURAL_DESIGN_${neuron.id}", design.take(240))

                _uiState.update {
                    it.copy(
                        aiNeuralDesign = design,
                        notaryHash = signature,
                        isGenerating = false,
                        isExportReady = true,
                        statusMessage = "Blueprint notarizat SHA-256: ${signature.take(12)}..."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        statusMessage = "Eroare generare AI: ${e.message ?: "verifică conexiunea"}."
                    )
                }
            }
        }
    }

    fun exportCurrentDesign(onResult: (File?) -> Unit) {
        val neuron = _uiState.value.currentNeuron ?: return
        val design = _uiState.value.aiNeuralDesign ?: return
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                pdfExportService.exportNeuralDesign(neuron, design)
            }
            _uiState.update {
                it.copy(
                    exportedPdfPath = file?.absolutePath,
                    statusMessage = if (file != null) "PDF salvat: ${file.name}" else "Eroare la exportul PDF."
                )
            }
            onResult(file)
        }
    }

    fun selectNeuron(neuron: NeuroBioRepository.NeuronModel) {
        _uiState.update { it.copy(currentNeuron = neuron) }
    }
}

data class NeuroBioUiState(
    val availableNeurons: List<NeuroBioRepository.NeuronModel> = emptyList(),
    val experiments: List<NeuroBioRepository.NeuralExperiment> = emptyList(),
    val currentNeuron: NeuroBioRepository.NeuronModel? = null,
    val aiNeuralDesign: String? = null,
    val notaryHash: String? = null,
    val exportedPdfPath: String? = null,
    val statusMessage: String? = null,
    val isGenerating: Boolean = false,
    val isExportReady: Boolean = false
)
