package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.MainRepository
import com.chemscanner.omniscient.marrow.services.GeminiService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs

data class NeuroTransmitters(
    val dopamine: Float = 0.55f,      // Motivational / D1-D2
    val serotonin: Float = 0.60f,     // Mood & Homeostasis / 5-HT
    val acetylcholine: Float = 0.55f, // Attention & Memory / nAChR
    val gaba: Float = 0.50f           // Primary Inhibitory / GABA-A
)

data class NeuroModUiState(
    val transmitters: NeuroTransmitters = NeuroTransmitters(),
    val neuralEfficiency: Float = 0.85f,
    val eiRatio: Float = 1.1f,               // Excitatory / Inhibitory balance
    val cognitiveProfile: String = "ECHILIBRU HOMEOSTATIC",
    val scannedPrecursors: List<String> = emptyList(),
    val isModulating: Boolean = false,
    val aiNeuroReport: String? = null
)

/**
 * REAL NEUROPHARMACOLOGY & SYNAPTIC EQUILIBRIUM SIMULATOR VIEWMODEL.
 * Models 4 major neurotransmitters (Dopamine, Serotonin, Acetylcholine, GABA),
 * computes Excitatory/Inhibitory (E/I) balance & homeostatic score, checks Room
 * scan history purely for informational precursor badges (never blocks the user),
 * and generates real AI neuropharmacology explanations.
 */
@HiltViewModel
class NeuroModulatorViewModel @Inject constructor(
    private val geminiService: GeminiService,
    private val mainRepository: MainRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(NeuroModUiState())
    val uiState: StateFlow<NeuroModUiState> = _uiState.asStateFlow()

    init {
        loadScannedPrecursors()
        recalculateBalance()
    }

    private fun loadScannedPrecursors() {
        viewModelScope.launch {
            val scans = runCatching { mainRepository.getAllScansSortedByDateDesc() }.getOrDefault(emptyList())
            val precursors = scans.filter {
                val n = it.chemicalName
                n.contains("Tyrosin", true) || n.contains("Tryptophan", true) ||
                    n.contains("Cholin", true) || n.contains("Glutam", true) ||
                    n.contains("Amino", true) || n.contains("Acid", true) ||
                    n.contains("Dopamin", true) || n.contains("Serotonin", true)
            }.map { it.chemicalName }.distinct().take(4)
            _uiState.update { it.copy(scannedPrecursors = precursors) }
        }
    }

    fun updateDopamine(value: Float) {
        _uiState.update { it.copy(transmitters = it.transmitters.copy(dopamine = value.coerceIn(0.05f, 1.0f))) }
        recalculateBalance()
    }

    fun updateSerotonin(value: Float) {
        _uiState.update { it.copy(transmitters = it.transmitters.copy(serotonin = value.coerceIn(0.05f, 1.0f))) }
        recalculateBalance()
    }

    fun updateAcetylcholine(value: Float) {
        _uiState.update { it.copy(transmitters = it.transmitters.copy(acetylcholine = value.coerceIn(0.05f, 1.0f))) }
        recalculateBalance()
    }

    fun updateGaba(value: Float) {
        _uiState.update { it.copy(transmitters = it.transmitters.copy(gaba = value.coerceIn(0.05f, 1.0f))) }
        recalculateBalance()
    }

    private fun recalculateBalance() {
        val t = _uiState.value.transmitters
        // Excitatory/modulatory drive vs GABAergic inhibition
        val excitatory = (t.dopamine * 0.45f + t.acetylcholine * 0.45f + t.serotonin * 0.10f)
        val eiRatio = (excitatory / t.gaba.coerceAtLeast(0.1f))

        // Optimal physiological homeostasis around D=0.60, 5-HT=0.60, ACh=0.60, GABA=0.55
        val dev = (abs(t.dopamine - 0.60f) + abs(t.serotonin - 0.60f) + abs(t.acetylcholine - 0.60f) + abs(t.gaba - 0.55f)) / 4f
        val homeostasis = (1.0f - dev * 1.4f).coerceIn(0.05f, 1.0f)

        val profile = when {
            t.gaba > 0.80f && eiRatio < 0.7f -> "INHIBIȚIE GABAERGICĂ (SEDARE)"
            t.dopamine > 0.85f && t.gaba < 0.35f -> "HIPER-DOPAMINERGIC (EXCITABILITATE)"
            t.serotonin < 0.25f -> "DEFICIT SEROTONINERGIC"
            t.acetylcholine > 0.70f && homeostasis > 0.72f -> "FOCALIZARE COLINERGICĂ OPTIMĂ"
            homeostasis >= 0.75f -> "ECHILIBRU HOMEOSTATIC"
            else -> "DEZECHILIBRU SINAPTIC"
        }

        _uiState.update {
            it.copy(
                neuralEfficiency = homeostasis,
                eiRatio = eiRatio,
                cognitiveProfile = profile
            )
        }
    }

    fun runNeuralOptimization() {
        val state = _uiState.value
        val t = state.transmitters
        viewModelScope.launch {
            _uiState.update { it.copy(isModulating = true) }
            val prompt = """
                Ești neurofarmacolog. Analizează educativ acest profil simulat de neurotransmițători:
                - Dopamină (căi D1/D2): ${(t.dopamine * 100).toInt()}%
                - Serotonină (receptori 5-HT): ${(t.serotonin * 100).toInt()}%
                - Acetilcolină (nAChR/mAChR): ${(t.acetylcholine * 100).toInt()}%
                - GABA (inhibitor GABA-A): ${(t.gaba * 100).toInt()}%
                - Raport E/I estimat: ${"%.2f".format(state.eiRatio)} | Profil: ${state.cognitiveProfile}
                
                Explică concis (3-4 propoziții în română) interacțiunile receptoriale reale și efectele acestui raport E/I asupra plasticității sinaptice și atenției.
            """.trimIndent()
            try {
                val report = geminiService.generateContent(prompt, "NEUROPHARMACOLOGIST")
                _uiState.update { it.copy(isModulating = false, aiNeuroReport = report) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isModulating = false, aiNeuroReport = "Eroare analiză AI: ${e.message ?: "verifică rețeaua"}.")
                }
            }
        }
    }
}
