package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.CernDataRepository
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.ln
import kotlin.math.max
import kotlin.random.Random

data class Particle(
    val name: String,
    val symbol: String,
    val massGev: Double,
    val charge: String,
    val spin: String,
    val decayChannel: String,
    val relativeCrossSection: Double,
    val discoveryYear: Int,
    val thresholdGev: Double = massGev * 2.0,
    val isStandardModel: Boolean = true
)

data class ColliderUiState(
    val selectedEnergyTev: Float = 13.6f, // Real LHC Run 3 center-of-mass energy (TeV)
    val isColliding: Boolean = false,
    val discoveredParticules: List<Particle> = emptyList(),
    val lastDiscovery: String? = null,
    val totalCollisions: Int = 0,
    val realCernStatus: String = "Se verifică CERN Vistars...",
    val isLhcOperational: Boolean = false,
    val realLhcEnergyTev: Float = 0f,
    val isCernDataSimulated: Boolean = true
)

/**
 * QUANTUM COLLIDER v3.0 (STANDARD MODEL PDG KINEMATIC SIMULATOR).
 * Strictly uses experimentally verified Standard Model particles (Particle Data Group values),
 * realistic LHC center-of-mass energies (0.1 - 13.6 TeV), and honest kinematic thresholds.
 * Zero fictional particles (no Tachyons, no 500 PeV, no fake "Confirmed by CERN" claims).
 */
@HiltViewModel
class QuantumColliderViewModel @Inject constructor(
    private val cernRepository: CernDataRepository,
    private val notary: BlockchainNotaryService,
    private val ttsService: TextToSpeechService
) : ViewModel() {

    private val _uiState = MutableStateFlow(ColliderUiState())
    val uiState: StateFlow<ColliderUiState> = _uiState.asStateFlow()

    // Verified Particle Data Group (PDG) Standard Model catalog
    private val standardModelCatalog = listOf(
        Particle("Boson Higgs", "H⁰", 125.11, "0", "0", "H → γγ / ZZ* → 4ℓ / bb̄", 0.055, 2012, thresholdGev = 250.0),
        Particle("Quark Top (t t̄)", "t", 172.69, "+2/3", "1/2", "t → W⁺b → ℓ⁺νb", 0.083, 1995, thresholdGev = 346.0),
        Particle("Boson Z", "Z⁰", 91.1876, "0", "1", "Z⁰ → e⁺e⁻ / μ⁺μ⁻", 0.21, 1983, thresholdGev = 183.0),
        Particle("Boson W±", "W±", 80.377, "±1", "1", "W → ℓν / qq̄'", 0.28, 1983, thresholdGev = 161.0),
        Particle("Quark Bottom (b b̄)", "b", 4.18, "-1/3", "1/2", "b → c W*", 0.45, 1977, thresholdGev = 10.0),
        Particle("Mezon Υ (Upsilon)", "Υ(1S)", 9.460, "0", "1", "Υ → μ⁺μ⁻", 0.35, 1977, thresholdGev = 20.0),
        Particle("Mezon J/ψ", "J/ψ", 3.0969, "0", "1", "J/ψ → e⁺e⁻ / μ⁺μ⁻", 0.55, 1974, thresholdGev = 7.0),
        Particle("Lepton Tau", "τ±", 1.7768, "±1", "1/2", "τ → μνμντ / πντ", 0.50, 1975, thresholdGev = 4.0),
        Particle("Quark Charm (c c̄)", "c", 1.27, "+2/3", "1/2", "c → s W*", 0.65, 1974, thresholdGev = 3.0),
        Particle("Mezon Pion π±", "π±", 0.1396, "±1", "0", "π⁺ → μ⁺νμ", 0.90, 1947, thresholdGev = 0.5)
    )

    init {
        fetchCernReferenceStatus()
    }

    private fun fetchCernReferenceStatus() {
        viewModelScope.launch {
            val status = cernRepository.fetchLiveLhcStatus()
            _uiState.update {
                it.copy(
                    realCernStatus = status.statusMessage,
                    isLhcOperational = status.isOperational && !status.isSimulated,
                    realLhcEnergyTev = if (!status.isSimulated) status.beamEnergyTev else 0f,
                    isCernDataSimulated = status.isSimulated
                )
            }
        }
    }

    fun updateEnergyTev(energyTev: Float) {
        _uiState.update { it.copy(selectedEnergyTev = energyTev.coerceIn(0.05f, 13.6f)) }
    }

    fun triggerCollision() {
        if (_uiState.value.isColliding) return

        viewModelScope.launch {
            val energyTev = _uiState.value.selectedEnergyTev
            val energyGev = energyTev * 1000.0

            _uiState.update {
                it.copy(
                    isColliding = true,
                    lastDiscovery = "Simulare coliziune p-p la √s = ${"%.2f".format(energyTev)} TeV..."
                )
            }

            delay(900)

            // Filter only kinematically allowed Standard Model states (√s >= threshold)
            val allowed = standardModelCatalog.filter { it.thresholdGev <= energyGev }
            if (allowed.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isColliding = false,
                        totalCollisions = it.totalCollisions + 1,
                        lastDiscovery = "Energia este sub pragul de producție selectat."
                    )
                }
                return@launch
            }

            // Weight selection by cross-section scaled weakly with ln(√s / threshold)
            val weights = allowed.map { p ->
                val phaseSpace = max(0.1, ln(energyGev / p.thresholdGev + 1.0))
                p.relativeCrossSection * phaseSpace
            }
            val totalWeight = weights.sum()
            var r = Random.nextDouble(0.0, totalWeight)
            var produced = allowed.last()
            for (i in allowed.indices) {
                r -= weights[i]
                if (r <= 0.0) {
                    produced = allowed[i]
                    break
                }
            }

            val summary = "Simulare p-p (${"%.2f".format(energyTev)} TeV): produs ${produced.name} (${produced.symbol}, ${produced.massGev} GeV/c²)"
            notary.notarizeDiscovery("SM_COLLIDER_SIM", summary)
            ttsService.speak("Simulare finalizată: ${produced.name}, masă ${produced.massGev} gigaelectronvolți.")

            _uiState.update { state ->
                state.copy(
                    isColliding = false,
                    totalCollisions = state.totalCollisions + 1,
                    discoveredParticules = (state.discoveredParticules + produced).takeLast(30),
                    lastDiscovery = "$summary • Canal: ${produced.decayChannel}"
                )
            }
        }
    }

    fun clearLog() {
        _uiState.update { it.copy(discoveredParticules = emptyList(), lastDiscovery = null) }
    }
}
