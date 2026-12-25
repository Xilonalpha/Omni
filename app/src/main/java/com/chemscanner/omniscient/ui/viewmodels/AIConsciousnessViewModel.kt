package com.chemscanner.omniscient.ui.viewmodels

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.MainRepository
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.LocalGgufEngineService
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Node position uses normalized [0f..1f] coordinates so Canvas adapts cleanly to any screen size.
 */
data class NeuralNode(
    val id: Int,
    val position: Offset,
    val activation: Float = 0.2f,
    val label: String,
    val eventCount: Int = 0
)

data class NeuralLink(
    val fromId: Int,
    val toId: Int,
    val strength: Float = 0.5f
)

data class ConsciousnessUiState(
    val nodes: List<NeuralNode> = emptyList(),
    val links: List<NeuralLink> = emptyList(),
    val totalScansCount: Int = 0,
    val totalEventsCount: Int = 0,
    val activeBackendLabel: String = "Cloud Gemini",
    val heapUsedMb: Long = 0,
    val heapMaxMb: Long = 0,
    val isEvolving: Boolean = false,
    val isSingularityProcessing: Boolean = false,
    val aiPhilosophyReport: String? = null,
    val existenceReport: String? = null,
    val activeThoughtStream: String = "Telemetrie locală sincronizată. Nicio interogare automată în fundal."
)

/**
 * AI DIAGNOSTICS & REASONING TELEMETRY LAB.
 * Displays real Room scan counts, real GlobalKnowledgeRepository system events,
 * real active inference engine (Local GGUF vs Cloud Gemini), and live JVM memory usage.
 * Removes fake random pixel nodes, fake biometric intelligence scores, and 10-minute background API loops.
 */
@HiltViewModel
class AIConsciousnessViewModel @Inject constructor(
    private val geminiService: GeminiService,
    private val localGgufEngine: LocalGgufEngineService,
    private val ttsService: TextToSpeechService,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val mainRepository: MainRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConsciousnessUiState())
    val uiState: StateFlow<ConsciousnessUiState> = _uiState.asStateFlow()

    private val domainModules = listOf(
        "Chimie" to listOf("SCAN", "CHEM", "LAB", "BIO_SONIC", "GREEN"),
        "Astrofizică" to listOf("DARK_MATTER", "BLACK_HOLE", "COSMIC", "ORBIT", "DSN", "SPACE"),
        "Biologie" to listOf("PHARMA", "GENOME", "FISH", "BIO"),
        "Senzori" to listOf("SPECTRAL", "ABYSSAL", "EMISAR", "SENSOR"),
        "Rețea/VPN" to listOf("VPN", "MESH", "SYNC", "SECURITY"),
        "AI Core" to listOf("AI", "CONSCIOUSNESS", "DIAGNOSTICS", "GGUF")
    )

    init {
        refreshMemoryAndScans()
        observeRealSystemState()
    }

    private fun observeRealSystemState() {
        viewModelScope.launch {
            globalKnowledge.events.collect { events ->
                val nodes = buildNormalizedGraph(events.map { it.module })
                val links = buildGraphLinks(nodes)
                val runtime = Runtime.getRuntime()
                val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)
                val maxMb = runtime.maxMemory() / (1024L * 1024L)

                _uiState.update {
                    it.copy(
                        nodes = nodes,
                        links = links,
                        totalEventsCount = events.size,
                        heapUsedMb = usedMb,
                        heapMaxMb = maxMb
                    )
                }
            }
        }

        viewModelScope.launch {
            localGgufEngine.state.collect { gguf ->
                val backend = if (gguf.isTakeoverEnabled && gguf.activeModelId != null) {
                    val specName = gguf.catalog.find { it.id == gguf.activeModelId }?.name ?: gguf.activeModelId
                    if (gguf.isModelLoadedInRam) "GGUF Local: $specName (RAM)" else "GGUF Local: $specName"
                } else {
                    "Cloud Gemini AI"
                }
                _uiState.update { it.copy(activeBackendLabel = backend) }
            }
        }
    }

    fun refreshMemoryAndScans() {
        viewModelScope.launch {
            val scanCount = withContext(Dispatchers.IO) {
                try {
                    mainRepository.getAllScansSortedByDateDesc().size
                } catch (_: Exception) {
                    0
                }
            }
            val runtime = Runtime.getRuntime()
            val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)
            val maxMb = runtime.maxMemory() / (1024L * 1024L)
            _uiState.update {
                it.copy(
                    totalScansCount = scanCount,
                    heapUsedMb = usedMb,
                    heapMaxMb = maxMb
                )
            }
        }
    }

    private fun buildNormalizedGraph(eventModules: List<String>): List<NeuralNode> {
        val count = domainModules.size
        val cx = 0.5f
        val cy = 0.52f
        val radiusX = 0.34f
        val radiusY = 0.32f
        val maxEvents = eventModules.size.coerceAtLeast(1)

        return domainModules.mapIndexed { index, (label, keywords) ->
            val angle = (index.toDouble() / count) * 2.0 * PI - PI / 2.0
            val nx = (cx + cos(angle).toFloat() * radiusX).coerceIn(0.12f, 0.88f)
            val ny = (cy + sin(angle).toFloat() * radiusY).coerceIn(0.16f, 0.86f)
            val hits = eventModules.count { mod ->
                keywords.any { kw -> mod.contains(kw, ignoreCase = true) }
            }
            val activation = (0.25f + (hits.toFloat() / maxEvents) * 0.75f).coerceIn(0.25f, 1.0f)
            NeuralNode(
                id = index,
                position = Offset(nx, ny),
                activation = activation,
                label = label,
                eventCount = hits
            )
        }
    }

    private fun buildGraphLinks(nodes: List<NeuralNode>): List<NeuralLink> {
        val links = mutableListOf<NeuralLink>()
        for (i in nodes.indices) {
            val next = (i + 1) % nodes.size
            val opp = (i + 3) % nodes.size
            links.add(NeuralLink(i, next, ((nodes[i].activation + nodes[next].activation) / 2f)))
            if (i < nodes.size / 2) {
                links.add(NeuralLink(i, opp, 0.35f))
            }
        }
        return links
    }

    /**
     * Runs a real AI diagnostics audit over actual Room scan count, system events, and active backend.
     */
    fun evolveNetwork() {
        viewModelScope.launch {
            refreshMemoryAndScans()
            _uiState.update {
                it.copy(
                    isEvolving = true,
                    activeThoughtStream = "Se analizează telemetria reală a sistemului..."
                )
            }

            val state = _uiState.value
            val recentEvents = globalKnowledge.events.value.takeLast(8)
                .joinToString("\n") { "- [${it.module}] ${it.description}" }
                .ifEmpty { "- Niciun eveniment înregistrat încă în această sesiune." }

            val prompt = """
                [AUDIT REAL ARHITECTURĂ AI & TELEMETRIE SISTEM]
                Motor AI activ: ${state.activeBackendLabel}
                Scanări salvate în baza de date locală Room: ${state.totalScansCount}
                Evenimente înregistrate în GlobalKnowledge: ${state.totalEventsCount}
                Memorie JVM utilizată: ${state.heapUsedMb} MB / ${state.heapMaxMb} MB
                Ultimele evenimente reale:
                $recentEvents

                Oferă un rezumat tehnic clar și onest în limba română despre activitatea reală a aplicației, resursele curente și sugestii practice pentru următoarele experimente din laborator.
            """.trimIndent()

            try {
                val report = geminiService.generateContent(prompt, "ANA - DIAGNOSTIC SISTEM")
                _uiState.update {
                    it.copy(
                        isEvolving = false,
                        aiPhilosophyReport = report,
                        existenceReport = null,
                        activeThoughtStream = "Audit de sistem finalizat (${state.totalEventsCount} evenimente, ${state.totalScansCount} scanări)."
                    )
                }
                globalKnowledge.logEvent("DIAGNOSTICS", "System telemetry audit completed", 2)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isEvolving = false,
                        aiPhilosophyReport = "Eroare audit AI: ${e.message ?: "necunoscută"}",
                        activeThoughtStream = "Eroare la interogarea motorului AI."
                    )
                }
            }
        }
    }

    /**
     * Synthesizes real cross-domain insights from the user's actual saved chemical scans in Room DB.
     */
    fun initiateSingularityConvergence() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSingularityProcessing = true,
                    activeThoughtStream = "Se încarcă scanările reale din baza de date locală..."
                )
            }

            val latestScans = withContext(Dispatchers.IO) {
                try {
                    mainRepository.getAllScansSortedByDateDesc().take(5)
                } catch (_: Exception) {
                    emptyList()
                }
            }

            if (latestScans.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isSingularityProcessing = false,
                        existenceReport = "Nu există încă scanări salvate în Arhiva locală. Scanează cel puțin un compus în Scanner Molecular pentru a genera o sinteză bazată pe datele tale reale.",
                        activeThoughtStream = "Arhivă locală goală (0 scanări)."
                    )
                }
                return@launch
            }

            val scanSummary = latestScans.joinToString("\n") { scan ->
                val desc = scan.resultDescription?.take(120) ?: "fără descriere"
                "- ${scan.chemicalName} (${scan.chemicalFormula}): $desc"
            }

            val prompt = """
                [SINTEZĂ CROSS-DOMAIN PE BAZA SCANĂRILOR REALE ALE UTILIZATORULUI]
                Ultimele ${latestScans.size} substanțe reale din baza de date Room:
                $scanSummary

                Analizează legăturile chimice, aplicațiile științifice și eventualele interacțiuni sau proprietăți comune dintre acești compuși reali în limba română.
            """.trimIndent()

            try {
                val report = geminiService.generateContent(prompt, "ANA - SINTEZĂ DATE")
                _uiState.update {
                    it.copy(
                        isSingularityProcessing = false,
                        existenceReport = report,
                        totalScansCount = latestScans.size.coerceAtLeast(it.totalScansCount),
                        activeThoughtStream = "Sinteză finalizată pentru ${latestScans.size} compuși din arhivă."
                    )
                }
                globalKnowledge.logEvent("DIAGNOSTICS", "Cross-scan synthesis for ${latestScans.size} items", 3)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSingularityProcessing = false,
                        existenceReport = "Eroare sinteză AI: ${e.message ?: "necunoscută"}",
                        activeThoughtStream = "Eroare comunicare AI."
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
