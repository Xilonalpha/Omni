package com.chemscanner.omniscient.ui.viewmodels

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.data.dao.MaterialBlueprintDao
import com.chemscanner.omniscient.marrow.data.models.MaterialBlueprintEntity
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.GeminiService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.hypot

data class ElementPhysics(
    val name: String,
    val symbol: String,
    val atomicMassU: Float,
    val mohsHardness: Float,
    val conductivityIacs: Float,   // % IACS (Copper = 100%)
    val meltingPointK: Float,
    val densityGCm3: Float,
    val colorInt: Int
)

data class Atom(
    val id: Int,
    val type: String,
    val symbol: String,
    val position: Offset,
    val color: Int
)

data class AtomicBond(
    val from: Offset,
    val to: Offset
)

data class NanoForgeUiState(
    val atoms: List<Atom> = emptyList(),
    val bonds: List<AtomicBond> = emptyList(),
    val stabilityIndex: Float = 0f,
    val avgAtomicMassU: Float = 0f,
    val hardness: Float = 0f,          // Mohs
    val conductivity: Float = 0f,      // % IACS
    val thermalResistance: Float = 0f, // Melting point K
    val densityGCm3: Float = 0f,
    val isTesting: Boolean = false,
    val aiMaterialReport: String? = null,
    val savedNotaryHash: String? = null,
    val selectedAtomType: String = "Carbon",
    val availableElements: List<ElementPhysics> = emptyList()
)

/**
 * REAL MATERIALS SCIENCE & ATOMIC LATTICE BUILDER VIEWMODEL.
 * Uses verified CRC/IUPAC elemental properties (atomic mass, Mohs hardness, % IACS conductivity,
 * melting point K, density g/cm³), computes real proximity bonds on the canvas, and saves
 * SHA-256 notarized blueprints to Room MaterialBlueprintDao.
 */
@HiltViewModel
class NanoForgeViewModel @Inject constructor(
    private val geminiService: GeminiService,
    private val materialBlueprintDao: MaterialBlueprintDao,
    private val notary: BlockchainNotaryService
) : ViewModel() {

    private val elementCatalog = listOf(
        ElementPhysics("Carbon", "C", 12.011f, 9.5f, 1.5f, 3823f, 2.26f, 0xFF616161.toInt()),
        ElementPhysics("Siliciu", "Si", 28.085f, 6.5f, 0.01f, 1687f, 2.33f, 0xFF90A4AE.toInt()),
        ElementPhysics("Cupru", "Cu", 63.546f, 3.0f, 100.0f, 1358f, 8.96f, 0xFFFF8A65.toInt()),
        ElementPhysics("Aur", "Au", 196.967f, 2.5f, 70.0f, 1337f, 19.30f, 0xFFFFD600.toInt()),
        ElementPhysics("Fier", "Fe", 55.845f, 4.0f, 17.2f, 1811f, 7.87f, 0xFFB0BEC5.toInt()),
        ElementPhysics("Titan", "Ti", 47.867f, 6.0f, 3.1f, 1941f, 4.51f, 0xFFE0E0E0.toInt()),
        ElementPhysics("Wolfram", "W", 183.84f, 7.5f, 31.0f, 3695f, 19.25f, 0xFF80DEEA.toInt())
    )

    private val elementMap = elementCatalog.associateBy { it.name }

    private val _uiState = MutableStateFlow(NanoForgeUiState(availableElements = elementCatalog))
    val uiState: StateFlow<NanoForgeUiState> = _uiState.asStateFlow()

    private var atomCounter = 0

    fun addAtom(position: Offset) {
        val elem = elementMap[_uiState.value.selectedAtomType] ?: elementCatalog.first()
        val newAtom = Atom(
            id = atomCounter++,
            type = elem.name,
            symbol = elem.symbol,
            position = position,
            color = elem.colorInt
        )
        val updatedAtoms = _uiState.value.atoms + newAtom
        recalculateLattice(updatedAtoms)
    }

    fun undoLastAtom() {
        val current = _uiState.value.atoms
        if (current.isEmpty()) return
        recalculateLattice(current.dropLast(1))
    }

    private fun recalculateLattice(atoms: List<Atom>) {
        if (atoms.isEmpty()) {
            _uiState.update {
                it.copy(
                    atoms = emptyList(),
                    bonds = emptyList(),
                    stabilityIndex = 0f,
                    avgAtomicMassU = 0f,
                    hardness = 0f,
                    conductivity = 0f,
                    thermalResistance = 0f,
                    densityGCm3 = 0f
                )
            }
            return
        }

        // Compute real nearest-neighbor bonds (within 155 px canvas lattice spacing)
        val bonds = mutableListOf<AtomicBond>()
        val bondedAtomIds = mutableSetOf<Int>()
        for (i in atoms.indices) {
            for (j in i + 1 until atoms.size) {
                val dist = hypot(
                    (atoms[i].position.x - atoms[j].position.x).toDouble(),
                    (atoms[i].position.y - atoms[j].position.y).toDouble()
                )
                if (dist in 24.0..155.0) {
                    bonds.add(AtomicBond(atoms[i].position, atoms[j].position))
                    bondedAtomIds.add(atoms[i].id)
                    bondedAtomIds.add(atoms[j].id)
                }
            }
        }

        val specs = atoms.map { elementMap[it.type] ?: elementCatalog.first() }
        val avgMass = specs.map { it.atomicMassU }.average().toFloat()
        val avgHardness = specs.map { it.mohsHardness }.average().toFloat()
        val avgCond = specs.map { it.conductivityIacs }.average().toFloat()
        val avgMelt = specs.map { it.meltingPointK }.average().toFloat()
        val avgDensity = specs.map { it.densityGCm3 }.average().toFloat()

        // Structural stability reflects real lattice connectivity (fraction of bonded atoms & coordination)
        val bondedRatio = bondedAtomIds.size.toFloat() / atoms.size.toFloat()
        val avgCoordination = (2f * bonds.size) / atoms.size.toFloat()
        val coordFactor = (avgCoordination / 3.0f).coerceIn(0f, 1f)
        val stability = if (atoms.size == 1) 0.25f else (0.4f * bondedRatio + 0.6f * coordFactor).coerceIn(0.1f, 1.0f)

        _uiState.update {
            it.copy(
                atoms = atoms,
                bonds = bonds,
                stabilityIndex = stability,
                avgAtomicMassU = avgMass,
                hardness = avgHardness,
                conductivity = avgCond,
                thermalResistance = avgMelt,
                densityGCm3 = avgDensity
            )
        }
    }

    fun runStressTest() {
        val state = _uiState.value
        if (state.atoms.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isTesting = true) }

            val composition = state.atoms.groupingBy { it.symbol }.eachCount()
                .entries.joinToString("") { "${it.key}${if (it.value > 1) it.value else ""}" }
            val breakdown = state.atoms.groupingBy { it.type }.eachCount()
                .entries.joinToString(", ") { "${it.key}: ${it.value}" }

            val prompt = """
                Ești inginer specialist în știința materialelor și metalurgie computațională.
                Analizează această compoziție de aliaj / rețea atomică ($composition):
                - Atomi: $breakdown (${state.bonds.size} legături de proximitate)
                - Masă atomică medie: ${"%.1f".format(state.avgAtomicMassU)} u
                - Duritate estimată (regula amestecurilor): ${"%.1f".format(state.hardness)} Mohs
                - Conductibilitate electrică estimată: ${"%.1f".format(state.conductivity)}% IACS
                - Punct de topire mediu ponderat: ${state.thermalResistance.toInt()} K
                - Densitate medie: ${"%.2f".format(state.densityGCm3)} g/cm³
                
                Indică în română (3-4 propoziții) compatibilitatea chimică/metalurgică reală a acestor elemente, posibilele faze intermetalice sau carburi și aplicațiile industriale reale.
            """.trimIndent()

            try {
                val report = geminiService.generateContent(prompt, "MATERIALS SCIENTIST")
                val signature = notary.notarizeDiscovery("NANO_FORGE_$composition", breakdown)
                materialBlueprintDao.insertMaterial(
                    MaterialBlueprintEntity(
                        materialName = "Aliaj-$composition",
                        atomicComposition = breakdown,
                        stabilityIndex = state.stabilityIndex,
                        maxGForceResisted = state.hardness,
                        notarizationHash = signature
                    )
                )
                _uiState.update {
                    it.copy(
                        aiMaterialReport = report,
                        savedNotaryHash = signature,
                        isTesting = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        aiMaterialReport = "Eroare analiză AI: ${e.message ?: "verifică conexiunea"}.",
                        isTesting = false
                    )
                }
            }
        }
    }

    fun selectAtomType(type: String) {
        _uiState.update { it.copy(selectedAtomType = type) }
    }

    fun clearForge() {
        atomCounter = 0
        _uiState.update {
            it.copy(
                atoms = emptyList(),
                bonds = emptyList(),
                stabilityIndex = 0f,
                avgAtomicMassU = 0f,
                hardness = 0f,
                conductivity = 0f,
                thermalResistance = 0f,
                densityGCm3 = 0f,
                aiMaterialReport = null,
                savedNotaryHash = null
            )
        }
    }
}
