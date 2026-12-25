package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.services.GeminiService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.pow

data class Atmosphere(
    val oxygen: Float,   // fraction 0..1
    val co2: Float,      // fraction 0..1
    val nitrogen: Float  // fraction 0..1 (O2 + CO2 + N2 = 1.0 strictly)
)

data class PlanetPreset(
    val id: String,
    val name: String,
    val solarFluxWm2: Float,  // Earth = 1361 W/m², Mars = 589 W/m², Venus = 2601 W/m²
    val albedo: Float,
    val greenhouseTau: Float,
    val pressureBar: Float,
    val atmosphere: Atmosphere
)

data class TerraformingUiState(
    val presets: List<PlanetPreset> = emptyList(),
    val selectedPresetId: String = "mars",
    val planetName: String = "Marte",
    val solarFluxWm2: Float = 589f,
    val albedo: Float = 0.25f,
    val greenhouseTau: Float = 0.05f,
    val pressureBar: Float = 0.006f,
    val atmosphere: Atmosphere = Atmosphere(0.001f, 0.953f, 0.046f),
    val equilibriumTempC: Float = -63f,
    val averageTemperature: Float = -60f,
    val vegetationProgress: Float = 0f,
    val habitabilityIndex: Float = 0.05f,
    val isProcessing: Boolean = false,
    val aiPlanetaryReport: String? = null
)

/**
 * REAL PLANETARY CLIMATE & STEFAN-BOLTZMANN TERRAFORMING SIMULATOR.
 * Computes exact radiative equilibrium temperature T_eq = (S*(1-A)/(4σ))^(1/4),
 * grey-atmosphere greenhouse surface temperature T_surf = T_eq * (1 + 0.75*τ_IR)^(1/4),
 * strictly conserves atmospheric gas fractions (O₂ + CO₂ + N₂ = 100%),
 * and computes an Earth Similarity / Habitability Index from T_surf, pressure, and O₂/CO₂ balance.
 */
@HiltViewModel
class TerraformingViewModel @Inject constructor(
    private val geminiService: GeminiService
) : ViewModel() {

    private val planetPresets = listOf(
        PlanetPreset("mars", "Marte", 589f, 0.25f, 0.05f, 0.006f, Atmosphere(0.001f, 0.953f, 0.046f)),
        PlanetPreset("earth", "Pământ (Referință)", 1361f, 0.30f, 0.78f, 1.013f, Atmosphere(0.21f, 0.0004f, 0.7896f)),
        PlanetPreset("venus", "Venus", 2601f, 0.76f, 220.0f, 92.0f, Atmosphere(0.0001f, 0.965f, 0.0349f)),
        PlanetPreset("trappist1e", "TRAPPIST-1e", 900f, 0.28f, 0.90f, 0.85f, Atmosphere(0.05f, 0.35f, 0.60f))
    )

    private val _uiState = MutableStateFlow(TerraformingUiState(presets = planetPresets))
    val uiState: StateFlow<TerraformingUiState> = _uiState.asStateFlow()

    companion object {
        private const val STEFAN_BOLTZMANN = 5.670374419e-8 // W·m⁻²·K⁻⁴
    }

    init {
        selectPreset("mars")
    }

    fun selectPreset(presetId: String) {
        val preset = planetPresets.find { it.id == presetId } ?: return
        _uiState.update {
            it.copy(
                selectedPresetId = preset.id,
                planetName = preset.name,
                solarFluxWm2 = preset.solarFluxWm2,
                albedo = preset.albedo,
                greenhouseTau = preset.greenhouseTau.coerceAtMost(10f),
                pressureBar = preset.pressureBar.coerceAtMost(5f),
                atmosphere = preset.atmosphere,
                aiPlanetaryReport = null
            )
        }
        recalculateClimate()
    }

    fun updateAlbedo(value: Float) {
        _uiState.update { it.copy(albedo = value.coerceIn(0.05f, 0.85f)) }
        recalculateClimate()
    }

    fun updateGreenhouseTau(value: Float) {
        _uiState.update { it.copy(greenhouseTau = value.coerceIn(0.0f, 10.0f)) }
        recalculateClimate()
    }

    fun updatePressureBar(value: Float) {
        _uiState.update { it.copy(pressureBar = value.coerceIn(0.006f, 5.0f)) }
        recalculateClimate()
    }

    /**
     * Converts CO₂ into O₂ via photosynthetic biomass while strictly conserving O₂ + CO₂ + N₂ = 1.0
     * and adding buffer N₂ where needed for breathable atmospheric engineering.
     */
    fun applyPhotosyntheticStep() {
        val s = _uiState.value
        val cur = s.atmosphere
        val co2Converted = minOf(0.06f, cur.co2)
        val newO2 = (cur.oxygen + co2Converted * 0.45f).coerceAtMost(0.24f)
        val newCo2 = (cur.co2 - co2Converted).coerceAtLeast(0.0004f)
        val newN2 = (1.0f - newO2 - newCo2).coerceAtLeast(0f)
        val norm = (newO2 + newCo2 + newN2).coerceAtLeast(0.001f)

        val nextAtm = Atmosphere(newO2 / norm, newCo2 / norm, newN2 / norm)
        val nextPressure = (s.pressureBar + 0.15f).coerceAtMost(1.2f)
        val nextTau = if (s.averageTemperature < 12f) (s.greenhouseTau + 0.35f).coerceAtMost(5.0f) else s.greenhouseTau

        _uiState.update {
            it.copy(
                atmosphere = nextAtm,
                pressureBar = nextPressure,
                greenhouseTau = nextTau
            )
        }
        recalculateClimate()
    }

    private fun recalculateClimate() {
        val s = _uiState.value
        // Exact Stefan-Boltzmann radiative equilibrium T_eq = (S * (1 - A) / (4 * σ))^(1/4)
        val absorbedFlux = s.solarFluxWm2.toDouble() * (1.0 - s.albedo.toDouble()) / 4.0
        val tEqK = (absorbedFlux / STEFAN_BOLTZMANN).pow(0.25)
        // Grey-atmosphere radiative-convective greenhouse scaling: T_surf = T_eq * (1 + 0.75 * τ_IR)^(1/4)
        val tSurfK = tEqK * (1.0 + 0.75 * s.greenhouseTau.toDouble()).pow(0.25)

        val tEqC = (tEqK - 273.15).toFloat()
        val tSurfC = (tSurfK - 273.15).toFloat()

        // Habitability components (Earth reference: 15°C, 1.0 bar, O2 21%, CO2 < 1%)
        val tempScore = (1.0f - (abs(tSurfC - 15f) / 65f)).coerceIn(0f, 1f)
        val pressureScore = when {
            s.pressureBar < 0.06f -> 0f // Below Armstrong limit (water boils at body temp)
            s.pressureBar in 0.5f..1.8f -> 1f
            s.pressureBar < 0.5f -> ((s.pressureBar - 0.06f) / 0.44f).coerceIn(0f, 1f)
            else -> (1.0f - (s.pressureBar - 1.8f) / 3.2f).coerceIn(0f, 1f)
        }
        val o2Score = (1.0f - abs(s.atmosphere.oxygen - 0.21f) / 0.21f).coerceIn(0f, 1f)
        val co2Penalty = if (s.atmosphere.co2 > 0.05f) 0.5f else 1.0f

        val habitability = ((tempScore * 0.40f + pressureScore * 0.30f + o2Score * 0.30f) * co2Penalty).coerceIn(0f, 1f)
        val vegetation = if (tSurfC in 0f..45f && s.pressureBar >= 0.15f) {
            (habitability * (s.atmosphere.oxygen / 0.21f).coerceIn(0.1f, 1f)).coerceIn(0f, 1f)
        } else 0f

        _uiState.update {
            it.copy(
                equilibriumTempC = tEqC,
                averageTemperature = tSurfC,
                habitabilityIndex = habitability,
                vegetationProgress = vegetation
            )
        }
    }

    fun requestAiPlanetaryAnalysis() {
        val s = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true) }
            val prompt = """
                Ești astrobiolog și climatolog planetar. Evaluează fezabilitatea reală a acestei configurații planetare (${s.planetName}):
                - Flux stelar: ${s.solarFluxWm2.toInt()} W/m² | Albedo: ${"%.2f".format(s.albedo)}
                - T_echilibru radiativ: ${"%.1f".format(s.equilibriumTempC)} °C | T_suprafață (cu efect de seră τ=${"%.2f".format(s.greenhouseTau)}): ${"%.1f".format(s.averageTemperature)} °C
                - Presiune atmosferică: ${"%.3f".format(s.pressureBar)} bar
                - Compoziție gaz: O₂=${"%.1f".format(s.atmosphere.oxygen * 100)}%, CO₂=${"%.1f".format(s.atmosphere.co2 * 100)}%, N₂=${"%.1f".format(s.atmosphere.nitrogen * 100)}%
                - Indice habitabilitate: ${(s.habitabilityIndex * 100).toInt()}%
                
                Oferă o analiză științifică realistă (3-4 propoziții în română), incluzând provocările fizice majore (ex. limita Armstrong, pierdere atmosferică fără magnetosferă).
            """.trimIndent()
            try {
                val report = geminiService.generateContent(prompt, "PLANETARY CLIMATOLOGIST")
                _uiState.update { it.copy(isProcessing = false, aiPlanetaryReport = report) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isProcessing = false, aiPlanetaryReport = "Eroare analiză AI: ${e.message ?: "verifică rețeaua"}.")
                }
            }
        }
    }
}
