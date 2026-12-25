package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.AbyssalRepository
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ABYSSAL DESCENT — Real Deep-Sea Hydrostatic & Bathymetric Physics Analyzer.
 * Depth is directly controlled by the user; pressure, thermocline temperature,
 * Mackenzie speed of sound, and pelagic zone are calculated deterministically.
 */
@HiltViewModel
class AbyssalViewModel @Inject constructor(
    private val abyssalRepository: AbyssalRepository,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val geminiService: GeminiService,
    private val ttsService: TextToSpeechService,
    private val notary: BlockchainNotaryService
) : ViewModel() {

    private val _uiState = MutableStateFlow(AbyssalUiState())
    val uiState: StateFlow<AbyssalUiState> = _uiState.asStateFlow()

    init {
        val zones = abyssalRepository.getExplorationZones()
        val initialZone = zones.firstOrNull()
        val initialDepth = 1000.0
        val telemetry = initialZone?.let { abyssalRepository.calculateDepthTelemetry(it, initialDepth) }
        _uiState.update {
            it.copy(
                zones = zones,
                selectedZone = initialZone,
                currentDepth = initialDepth,
                telemetry = telemetry
            )
        }
    }

    fun selectZone(zone: AbyssalRepository.AbyssalZone) {
        val clampedDepth = _uiState.value.currentDepth.coerceIn(0.0, zone.maxDepth)
        val telemetry = abyssalRepository.calculateDepthTelemetry(zone, clampedDepth)
        _uiState.update {
            it.copy(
                selectedZone = zone,
                currentDepth = clampedDepth,
                telemetry = telemetry,
                abyssalIntel = null
            )
        }
    }

    fun updateDepth(newDepthMeters: Double) {
        val zone = _uiState.value.selectedZone ?: return
        val clamped = newDepthMeters.coerceIn(0.0, zone.maxDepth)
        val telemetry = abyssalRepository.calculateDepthTelemetry(zone, clamped)
        _uiState.update {
            it.copy(
                currentDepth = clamped,
                telemetry = telemetry
            )
        }
    }

    fun performAbyssalAnalysis() {
        val zone = _uiState.value.selectedZone ?: return
        val t = _uiState.value.telemetry ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzing = true) }

            val prompt = """
                [RAPORT OCEANOGRAFIC ȘI GEOLOGIC]
                Fosă oceanică: ${zone.name} (${"%.3f".format(zone.latitude)}°, ${"%.3f".format(zone.longitude)}°)
                Adâncime analizată: ${t.depthMeters.toInt()} m / ${zone.maxDepth.toInt()} m (${t.pelagicZone})
                Presiune hidrostatică calculată: ${"%.1f".format(t.pressureAtm)} atm (${"%.2f".format(t.pressureMpa)} MPa)
                Temperatură estimată: ${"%.2f".format(t.temperatureC)} °C | Salinitate: ${"%.1f".format(t.salinityPsu)} PSU
                Viteza sunetului (ecuația Mackenzie): ${"%.1f".format(t.soundSpeedMs)} m/s
                Lumină solară reziduală: ${"%.4f".format(t.sunlightPercent)}%
                Trăsături geologice cunoscute: ${zone.features.joinToString(", ")}

                Oferă o analiză științifică riguroasă în limba română (fără mituri sau speculații fantastice) privind:
                1. Geologia și tectonica acestei fose la adâncimea selectată.
                2. Ecosistemul și adaptările biologice reale (ex. piezoliți/TMAO, bioluminescență, chemosinteză).
                3. Provocările inginerești pentru submersibile la această presiune.
            """.trimIndent()

            try {
                val analysis = geminiService.generateContent(prompt, "ANA - OCEANOGRAF")
                val isError = analysis.startsWith("Eroare", ignoreCase = true) ||
                    analysis.startsWith("Error", ignoreCase = true) ||
                    analysis.contains("API Key", ignoreCase = true)
                _uiState.update { it.copy(abyssalIntel = analysis, isAnalyzing = false) }

                if (!isError) {
                    notary.notarizeDiscovery(
                        "ABYSSAL_SURVEY",
                        "Zone:${zone.name}|Depth:${t.depthMeters.toInt()}m|Pressure:${"%.1f".format(t.pressureAtm)}atm"
                    )
                    globalKnowledge.logEvent(
                        "ABYSSAL",
                        "Oceanographic profile ${zone.name} @ ${t.depthMeters.toInt()}m (${"%.1f".format(t.pressureAtm)} atm)",
                        2
                    )
                    ttsService.speak("Analiză oceanografică finalizată la ${t.depthMeters.toInt()} metri în ${zone.name}.")
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        abyssalIntel = "Eroare comunicare AI: ${e.message ?: "necunoscută"}"
                    )
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        ttsService.stop()
    }
}

data class AbyssalUiState(
    val zones: List<AbyssalRepository.AbyssalZone> = emptyList(),
    val selectedZone: AbyssalRepository.AbyssalZone? = null,
    val currentDepth: Double = 1000.0,
    val telemetry: AbyssalRepository.DepthTelemetry? = null,
    val isAnalyzing: Boolean = false,
    val abyssalIntel: String? = null
)
