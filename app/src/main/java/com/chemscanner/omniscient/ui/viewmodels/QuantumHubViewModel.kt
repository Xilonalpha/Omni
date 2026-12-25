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
import java.security.SecureRandom
import javax.inject.Inject
import kotlin.math.sqrt

data class Qubit(
    val id: Int,
    val prob0: Double,
    val prob1: Double,
    val isEntangled: Boolean = false,
    val lastMeasured: Int? = null
)

data class BasisProbability(
    val bitstring: String,
    val probability: Double
)

data class QuantumUiState(
    val qubits: List<Qubit> = emptyList(),
    val selectedQubit: Int = 0,
    val basisProbabilities: List<BasisProbability> = emptyList(),
    val gateLog: List<String> = emptyList(),
    val lastMeasurementBits: String? = null,
    val isComputing: Boolean = false,
    val quantumAnalysis: String? = null
)

/**
 * REAL 4-QUBIT STATEVECTOR QUANTUM CIRCUIT SIMULATOR (16 complex amplitudes, ψ ∈ ℂ¹⁶).
 * Implements exact unitary matrices: Hadamard (H), Pauli-X (X), Pauli-Z (Z), CNOT,
 * Bell & GHZ entangled states, Born-rule marginal probabilities, and SecureRandom projective collapse.
 */
@HiltViewModel
class QuantumHubViewModel @Inject constructor(
    private val geminiService: GeminiService
) : ViewModel() {

    private val numQubits = 4
    private val numStates = 1 shl numQubits // 16 basis states

    // Real & Imaginary parts of the 16-dimensional statevector
    private var re = DoubleArray(numStates)
    private var im = DoubleArray(numStates)
    private val rng = SecureRandom()

    private val _uiState = MutableStateFlow(QuantumUiState())
    val uiState: StateFlow<QuantumUiState> = _uiState.asStateFlow()

    init {
        resetProcessor()
    }

    fun selectQubit(index: Int) {
        if (index in 0 until numQubits) {
            _uiState.update { it.copy(selectedQubit = index) }
        }
    }

    fun applyHadamard(q: Int = _uiState.value.selectedQubit) {
        val invSqrt2 = 1.0 / sqrt(2.0)
        val bit = 1 shl (numQubits - 1 - q)
        for (i in 0 until numStates) {
            if ((i and bit) == 0) {
                val j = i or bit
                val r0 = re[i]; val i0 = im[i]
                val r1 = re[j]; val i1 = im[j]
                re[i] = (r0 + r1) * invSqrt2
                im[i] = (i0 + i1) * invSqrt2
                re[j] = (r0 - r1) * invSqrt2
                im[j] = (i0 - i1) * invSqrt2
            }
        }
        publishState("H(q$q)")
    }

    fun applyPauliX(q: Int = _uiState.value.selectedQubit) {
        val bit = 1 shl (numQubits - 1 - q)
        for (i in 0 until numStates) {
            if ((i and bit) == 0) {
                val j = i or bit
                val tr = re[i]; val ti = im[i]
                re[i] = re[j]; im[i] = im[j]
                re[j] = tr; im[j] = ti
            }
        }
        publishState("X(q$q)")
    }

    fun applyPauliZ(q: Int = _uiState.value.selectedQubit) {
        val bit = 1 shl (numQubits - 1 - q)
        for (i in 0 until numStates) {
            if ((i and bit) != 0) {
                re[i] = -re[i]
                im[i] = -im[i]
            }
        }
        publishState("Z(q$q)")
    }

    fun applyCnot(control: Int = _uiState.value.selectedQubit, target: Int = (_uiState.value.selectedQubit + 1) % numQubits) {
        if (control == target) return
        val ctrlBit = 1 shl (numQubits - 1 - control)
        val tgtBit = 1 shl (numQubits - 1 - target)
        for (i in 0 until numStates) {
            if ((i and ctrlBit) != 0 && (i and tgtBit) == 0) {
                val j = i or tgtBit
                val tr = re[i]; val ti = im[i]
                re[i] = re[j]; im[i] = im[j]
                re[j] = tr; im[j] = ti
            }
        }
        publishState("CNOT(q$control→q$target)")
    }

    fun prepareBellState() {
        resetArrays()
        applyHadamard(0)
        applyCnot(0, 1)
    }

    fun prepareGhzState() {
        resetArrays()
        applyHadamard(0)
        applyCnot(0, 1)
        applyCnot(1, 2)
        applyCnot(2, 3)
    }

    /**
     * Exact Born-rule projective measurement of all 4 qubits using SecureRandom.
     */
    fun measureAll() {
        val r = rng.nextDouble()
        var cumulative = 0.0
        var collapsedIndex = numStates - 1
        for (i in 0 until numStates) {
            cumulative += re[i] * re[i] + im[i] * im[i]
            if (r <= cumulative) {
                collapsedIndex = i
                break
            }
        }
        // Collapse statevector to |collapsedIndex>
        re.fill(0.0)
        im.fill(0.0)
        re[collapsedIndex] = 1.0

        val bitstring = collapsedIndex.toString(2).padStart(numQubits, '0')
        publishState("MEASURE → |$bitstring⟩", measuredBits = bitstring)
    }

    fun explainCircuitWithAi() {
        val state = _uiState.value
        val activeStates = state.basisProbabilities.filter { it.probability > 0.001 }
            .joinToString(", ") { "|${it.bitstring}⟩: ${"%.1f".format(it.probability * 100)}%" }
        val gates = state.gateLog.takeLast(10).joinToString(" → ").ifBlank { "Stare inițială |0000⟩" }

        viewModelScope.launch {
            _uiState.update { it.copy(isComputing = true) }
            val prompt = """
                Ești fizician specialist în calcul cuantic. Explică concis (3-4 propoziții în română) starea acestui registru real cu 4 qubiți:
                - Porți aplicate: $gates
                - Distribuția Born (|α|²): $activeStates
                Menționează dacă există superpoziție sau entanglement (inseparabilitate cuantică).
            """.trimIndent()
            try {
                val explanation = geminiService.generateContent(prompt, "QUANTUM PHYSICIST")
                _uiState.update { it.copy(isComputing = false, quantumAnalysis = explanation) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isComputing = false, quantumAnalysis = "Eroare conectare AI: ${e.message ?: "verifică rețeaua"}.")
                }
            }
        }
    }

    private fun resetArrays() {
        re = DoubleArray(numStates)
        im = DoubleArray(numStates)
        re[0] = 1.0
    }

    fun resetProcessor() {
        resetArrays()
        _uiState.update {
            QuantumUiState(
                qubits = computeQubitMarginals(null),
                selectedQubit = 0,
                basisProbabilities = computeBasisProbabilities(),
                gateLog = listOf("INIT |0000⟩")
            )
        }
    }

    private fun publishState(gateLabel: String, measuredBits: String? = null) {
        val basis = computeBasisProbabilities()
        val qubits = computeQubitMarginals(measuredBits)
        _uiState.update {
            it.copy(
                qubits = qubits,
                basisProbabilities = basis,
                gateLog = (it.gateLog + gateLabel).takeLast(12),
                lastMeasurementBits = measuredBits ?: it.lastMeasurementBits
            )
        }
    }

    private fun computeBasisProbabilities(): List<BasisProbability> {
        return List(numStates) { i ->
            val p = (re[i] * re[i] + im[i] * im[i]).coerceIn(0.0, 1.0)
            BasisProbability(
                bitstring = i.toString(2).padStart(numQubits, '0'),
                probability = p
            )
        }
    }

    private fun computeQubitMarginals(measuredBits: String?): List<Qubit> {
        // Detect entanglement simply by checking if multiple non-zero basis states exist with correlated bits
        val nonZeroStates = (0 until numStates).filter { (re[it] * re[it] + im[it] * im[it]) > 1e-6 }
        return List(numQubits) { q ->
            val bit = 1 shl (numQubits - 1 - q)
            var p1 = 0.0
            for (i in 0 until numStates) {
                if ((i and bit) != 0) p1 += re[i] * re[i] + im[i] * im[i]
            }
            val p0 = (1.0 - p1).coerceIn(0.0, 1.0)
            val entangled = nonZeroStates.size > 1 && p1 in 0.01..0.99 && _uiState.value.gateLog.any { it.startsWith("CNOT") }
            Qubit(
                id = q,
                prob0 = p0,
                prob1 = p1.coerceIn(0.0, 1.0),
                isEntangled = entangled,
                lastMeasured = measuredBits?.getOrNull(q)?.digitToIntOrNull()
            )
        }
    }
}
