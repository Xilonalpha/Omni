package com.chemscanner.omniscient.ui.viewmodels

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.data.dao.DiscoveredPlanetDao
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.MainRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class CityObject(
    val id: String,
    val type: String, // "MOLECULE", "EXOPLANET", "TELEMETRY"
    val title: String,
    val subtitle: String,
    val details: String,
    val position: Offset
)

data class MeshCityUiState(
    val playerPosition: Offset = Offset.Zero,
    val activeObjects: List<CityObject> = emptyList(),
    val selectedObject: CityObject? = null,
    val currentSector: String = "ARHIVA AKASHA LOCALĂ",
    val worldScale: Float = 1.0f,
    val moleculeCount: Int = 0,
    val planetCount: Int = 0,
    val eventCount: Int = 0,
    val isLoading: Boolean = true
)

/**
 * REAL AKASHA SPATIAL DATA MAP VIEWMODEL.
 * Maps actual local Room ScanHistory records, DiscoveredPlanetEntity records,
 * and live GlobalKnowledgeRepository telemetry events onto a deterministic 2D coordinate grid.
 */
@HiltViewModel
class MeshCityViewModel @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val planetDao: DiscoveredPlanetDao,
    private val mainRepository: MainRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MeshCityUiState())
    val uiState: StateFlow<MeshCityUiState> = _uiState.asStateFlow()

    init {
        refreshRealNodes()
    }

    fun refreshRealNodes() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            val scans = runCatching { mainRepository.getAllScansSortedByDateDesc() }.getOrDefault(emptyList())
            val planets = runCatching { planetDao.getDiscoveredPlanets().firstOrNull() }.getOrNull().orEmpty()
            val events = globalKnowledge.events.value.takeLast(12).reversed()

            val nodes = mutableListOf<CityObject>()

            // Inner ring: Real scanned molecules from Room
            scans.take(18).forEachIndexed { idx, scan ->
                val total = scans.take(18).size.coerceAtLeast(1)
                val angle = (2.0 * PI * idx / total)
                val radius = 140f + (idx % 2) * 55f
                nodes.add(
                    CityObject(
                        id = "mol_${scan.id}",
                        type = "MOLECULE",
                        title = scan.chemicalName.ifBlank { "Compus #${scan.id}" },
                        subtitle = scan.chemicalFormula.ifBlank { "Formulă neînregistrată" },
                        details = buildString {
                            appendLine("Tip: Scanare Moleculară Reală (Room DB)")
                            appendLine("Compus: ${scan.chemicalName}")
                            if (scan.chemicalFormula.isNotBlank()) appendLine("Formulă: ${scan.chemicalFormula}")
                            if (!scan.resultDescription.isNullOrBlank()) appendLine("Analiză: ${scan.resultDescription}")
                        }.trim(),
                        position = Offset(
                            x = (cos(angle) * radius).toFloat(),
                            y = (sin(angle) * radius).toFloat()
                        )
                    )
                )
            }

            // Middle ring: Real discovered exoplanets from Room
            planets.take(18).forEachIndexed { idx, planet ->
                val total = planets.take(18).size.coerceAtLeast(1)
                val angle = (2.0 * PI * idx / total) + 0.35
                val radius = 290f + (idx % 2) * 50f
                nodes.add(
                    CityObject(
                        id = "pl_${planet.name}",
                        type = "EXOPLANET",
                        title = planet.name,
                        subtitle = "${planet.type} • ${"%.1f".format(planet.temperature)} K",
                        details = buildString {
                            appendLine("Tip: Exoplanetă Salvata (NASA/TESS Room DB)")
                            appendLine("Stea gazdă: ${planet.hostStar}")
                            appendLine("Coordonate: RA ${"%.3f".format(planet.ra)}° / Dec ${"%.3f".format(planet.dec)}°")
                            appendLine("Rază: ${"%.2f".format(planet.radius)} R⊕ | Gravitație: ${"%.2f".format(planet.gravity)} g")
                            appendLine("Temperatură: ${"%.0f".format(planet.temperature)} K | Sursă: ${planet.telescopeSource}")
                        }.trim(),
                        position = Offset(
                            x = (cos(angle) * radius).toFloat(),
                            y = (sin(angle) * radius).toFloat()
                        )
                    )
                )
            }

            // Outer ring: Real system telemetry events
            events.forEachIndexed { idx, ev ->
                val total = events.size.coerceAtLeast(1)
                val angle = (2.0 * PI * idx / total) + 0.15
                val radius = 430f
                nodes.add(
                    CityObject(
                        id = "ev_${ev.timestamp}_$idx",
                        type = "TELEMETRY",
                        title = ev.module,
                        subtitle = ev.description.take(42),
                        details = buildString {
                            appendLine("Tip: Eveniment Telemetrie Sistem")
                            appendLine("Sursă: ${ev.module}")
                            appendLine("Importanță: ${ev.importance}/5")
                            appendLine("Mesaj: ${ev.description}")
                        }.trim(),
                        position = Offset(
                            x = (cos(angle) * radius).toFloat(),
                            y = (sin(angle) * radius).toFloat()
                        )
                    )
                )
            }

            val sector = planets.firstOrNull()?.let { "SECTOR: ${it.name}" }
                ?: if (scans.isNotEmpty()) "ARHIVA AKASHA (${scans.size} MOLECULE)"
                else "GRILĂ LOCALĂ (0 ÎNREGISTRĂRI)"

            _uiState.update {
                it.copy(
                    activeObjects = nodes,
                    currentSector = sector,
                    moleculeCount = scans.size,
                    planetCount = planets.size,
                    eventCount = events.size,
                    isLoading = false
                )
            }
        }
    }

    fun movePlayer(delta: Offset) {
        _uiState.update { state ->
            val scale = state.worldScale.coerceAtLeast(0.4f)
            val newPos = Offset(
                (state.playerPosition.x + delta.x / scale).coerceIn(-700f, 700f),
                (state.playerPosition.y + delta.y / scale).coerceIn(-700f, 700f)
            )
            state.copy(playerPosition = newPos)
        }
    }

    fun centerView() {
        _uiState.update { it.copy(playerPosition = Offset.Zero, worldScale = 1.0f) }
    }

    fun modulateScale(newScale: Float) {
        _uiState.update { it.copy(worldScale = newScale.coerceIn(0.4f, 2.0f)) }
    }

    fun interactWithObject(obj: CityObject) {
        _uiState.update { it.copy(selectedObject = obj) }
    }

    fun dismissSelection() {
        _uiState.update { it.copy(selectedObject = null) }
    }
}
