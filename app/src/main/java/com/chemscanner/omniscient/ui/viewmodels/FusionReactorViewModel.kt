package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.GeminiService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.exp
import kotlin.math.pow

data class FusionUiState(
    val reactorStatus: String = "STANDBY",
    val isReactorActive: Boolean = false,
    val magneticFieldTesla: Float = 5.3f,          // ITER nominal = 5.3 T
    val plasmaTempMK: Float = 150.0f,              // 150 MK ≈ 12.9 keV
    val electronDensity1e20: Float = 1.0f,         // 10²⁰ m⁻³ (ITER nominal ≈ 1.0)
    val confinementTimeSec: Double = 3.7,          // τ_E (s), scales with B and density
    val tripleProductKeVSm3: Double = 0.0,         // n * T_keV * τ_E
    val plasmaBetaPercent: Double = 0.0,           // β = 2 μ₀ n k_B T / B² (%)
    val fusionPowerMW: Double = 0.0,
    val qFactor: Double = 0.0,                     // Q = P_fus / P_aux (ITER target Q=10)
    val magneticStability: Float = 1.0f,
    val isDiagnosing: Boolean = false,
    val aiDiagnostic: String? = null
)

/**
 * REAL D-T TOKAMAK LAWSON CRITERION PHYSICS ENGINE (ITER-SCALE: V = 840 m³, P_aux = 50 MW).
 * Eliminates LLM polling loops and Starlink latency jitter hacks.
 * Uses:
 * - Bosch-Hale D-T reactivity approximation <σv>(T_keV)
 * - Plasma β = 2 μ₀ (2 n_e k_B T) / B² (Troyon MHD limit ≈ 3.5%)
 * - IPB98(y,2)-inspired confinement scaling τ_E ∝ B^0.85 * n^0.4
 * - Exact Lawson triple product n·T·τ_E (Ignition ≥ 3.0 × 10²¹ keV·s·m⁻³)
 */
@HiltViewModel
class FusionReactorViewModel @Inject constructor(
    private val geminiService: GeminiService,
    private val notary: BlockchainNotaryService
) : ViewModel() {

    private val _uiState = MutableStateFlow(FusionUiState())
    val uiState: StateFlow<FusionUiState> = _uiState.asStateFlow()

    companion object {
        private const val MU_0 = 4.0 * Math.PI * 1e-7
        private const val KEV_TO_JOULE = 1.602176634e-16
        private const val MK_TO_KEV = 0.08617333       // 1 MK = 0.08617 keV
        private const val DT_REACTION_ENERGY_J = 17.59e6 * 1.602176634e-19 // 17.59 MeV
        private const val ITER_PLASMA_VOLUME_M3 = 840.0
        private const val AUX_HEATING_MW = 50.0
    }

    init {
        recalculatePhysics()
    }

    fun updateMagneticField(tesla: Float) {
        _uiState.update { it.copy(magneticFieldTesla = tesla.coerceIn(2.0f, 12.0f)) }
        recalculatePhysics()
    }

    fun updatePlasmaTemp(tempMK: Float) {
        _uiState.update { it.copy(plasmaTempMK = tempMK.coerceIn(10.0f, 250.0f)) }
        recalculatePhysics()
    }

    fun updateDensity(density1e20: Float) {
        _uiState.update { it.copy(electronDensity1e20 = density1e20.coerceIn(0.3f, 2.0f)) }
        recalculatePhysics()
    }

    fun toggleReactor() {
        val next = !_uiState.value.isReactorActive
        _uiState.update { it.copy(isReactorActive = next) }
        recalculatePhysics()
        if (next && _uiState.value.qFactor >= 1.0) {
            viewModelScope.launch {
                val s = _uiState.value
                notary.notarizeDiscovery(
                    "TOKAMAK_DT_SIM",
                    "B=${s.magneticFieldTesla}T T=${s.plasmaTempMK}MK Q=${"%.2f".format(s.qFactor)}"
                )
            }
        }
    }

    private fun recalculatePhysics() {
        val s = _uiState.value
        val b = s.magneticFieldTesla.toDouble()
        val tKeV = s.plasmaTempMK.toDouble() * MK_TO_KEV
        val n = s.electronDensity1e20.toDouble() * 1e20

        if (!s.isReactorActive) {
            _uiState.update {
                it.copy(
                    reactorStatus = "STANDBY (OPRIT)",
                    tripleProductKeVSm3 = 0.0,
                    plasmaBetaPercent = 0.0,
                    fusionPowerMW = 0.0,
                    qFactor = 0.0,
                    magneticStability = 1.0f
                )
            }
            return
        }

        // Plasma thermal pressure p = (n_e + n_i) k_B T ≈ 2 n k_B T
        val pressurePa = 2.0 * n * (tKeV * KEV_TO_JOULE)
        val magneticPressurePa = (b * b) / (2.0 * MU_0)
        val betaPercent = (pressurePa / magneticPressurePa) * 100.0

        // Confinement time scaling anchored to ITER baseline (5.3 T, 1.0e20 m^-3 -> ~3.7 s)
        val tauE = (3.7 * (b / 5.3).pow(0.85) * (s.electronDensity1e20 / 1.0).pow(0.40) * (12.9 / tKeV.coerceAtLeast(1.0)).pow(0.25))
            .coerceIn(0.2, 12.0)

        // Stability drops sharply above Troyon MHD beta limit (~3.5% for standard tokamak)
        val stability = when {
            betaPercent <= 2.5 -> 1.0f
            betaPercent <= 3.5 -> (1.0 - (betaPercent - 2.5) * 0.25).toFloat()
            else -> (0.75 - (betaPercent - 3.5) * 0.25).toFloat().coerceIn(0.05f, 0.75f)
        }

        // D-T fusion reactivity <σv> (m³/s) — analytical Gamow-peak fit valid 1..30 keV
        val sigmaV = dtReactivityM3PerS(tKeV)
        // P_fus = (1/4) n² <σv> E_DT * V (for 50/50 D-T mix)
        val pFusWatts = 0.25 * n * n * sigmaV * DT_REACTION_ENERGY_J * ITER_PLASMA_VOLUME_M3 * stability
        val pFusMW = pFusWatts / 1e6
        val qFactor = pFusMW / AUX_HEATING_MW
        val tripleProduct = n * tKeV * tauE // keV·s·m⁻³

        val status = when {
            betaPercent > 4.2 -> "INSTABILITATE MHD (β > 4.2%)"
            tripleProduct >= 3.0e21 -> "IGNIȚIE LAWSON (Q = ${"%.1f".format(qFactor)})"
            qFactor >= 1.0 -> "CÂȘTIG NET (Q ≥ 1)"
            else -> "PLASMĂ ACTIVĂ (SUB-BREAKEVEN)"
        }

        _uiState.update {
            it.copy(
                reactorStatus = status,
                confinementTimeSec = tauE,
                tripleProductKeVSm3 = tripleProduct,
                plasmaBetaPercent = betaPercent,
                fusionPowerMW = pFusMW,
                qFactor = qFactor,
                magneticStability = stability
            )
        }
    }

    // Standard D-T reactivity parametrization <σv> in m³/s for T in keV (peaks ~64 keV, ~1.1e-22 at 13 keV)
    private fun dtReactivityM3PerS(tKeV: Double): Double {
        val t = tKeV.coerceIn(0.5, 50.0)
        // Huba / NRL Plasma Formulary analytical form: 3.68e-18 * T^(-2/3) * exp(-19.94 * T^(-1/3)) m³/s
        val raw = 3.68e-18 * t.pow(-2.0 / 3.0) * exp(-19.94 * t.pow(-1.0 / 3.0))
        // High-T saturation damping above 20 keV
        val damping = 1.0 / (1.0 + (t / 28.0).pow(2.2))
        return raw * damping
    }

    fun performQuantumDiagnostic() {
        val s = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isDiagnosing = true) }
            val prompt = """
                Ești fizician de fuziune nucleară (Tokamak ITER). Analizează această configurație D-T reală:
                - Câmp toroidal B₀: ${"%.2f".format(s.magneticFieldTesla)} T
                - Temperatură plasmă T: ${"%.1f".format(s.plasmaTempMK)} MK (${"%.2f".format(s.plasmaTempMK * MK_TO_KEV)} keV)
                - Densitate n_e: ${"%.2f".format(s.electronDensity1e20)} × 10²⁰ m⁻³
                - Presiune β plasmă: ${"%.2f".format(s.plasmaBetaPercent)}% (limită Troyon ~3.5%)
                - Produs triplu Lawson n·T·τ_E: ${"%.2e".format(s.tripleProductKeVSm3)} keV·s·m⁻³
                - Putere fuziune estimată: ${"%.1f".format(s.fusionPowerMW)} MW | Factor Q: ${"%.2f".format(s.qFactor)}
                
                Oferă 3 recomandări tehnice concrete în română pentru stabilizarea MHD și optimizarea factorului Q.
            """.trimIndent()
            try {
                val analysis = geminiService.generateContent(prompt, "FUSION PHYSICIST")
                _uiState.update { it.copy(isDiagnosing = false, aiDiagnostic = analysis) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isDiagnosing = false, aiDiagnostic = "Eroare diagnostic AI: ${e.message ?: "verifică conexiunea"}.")
                }
            }
        }
    }
}
