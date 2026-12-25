package com.chemscanner.omniscient.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.data.dao.DiscoveredPlanetDao
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.pow
import kotlin.math.sqrt

data class ColonyShip(
    val id: String,
    val name: String,
    val destination: String,
    val sourceLabel: String,
    val distanceLy: Double,
    val earthTimeYears: Double,
    val shipTimeYears: Double,
    val lorentzGamma: Double,
    val kineticEnergyEj: Double, // Exajoules for payload mass
    val status: String
)

data class GalaxyUiState(
    val activeShips: List<ColonyShip> = emptyList(),
    val selectedDestination: ColonyShip? = null,
    val cruiseVelocityC: Float = 0.20f, // 0.05 c .. 0.90 c
    val payloadMassTons: Float = 1000f, // 10 .. 10000 metric tons
    val isAnalyzingExpansion: Boolean = false,
    val missionDirective: String? = null,
    val dataSourceNote: String = "Exoplanete descoperite local + catalog verificat NASA"
)

/**
 * INTERSTELLAR RELATIVISTIC TRANSIT PLANNER (ex-Galaxy Migration Hub).
 * Replaces fake 1.25M colonists & RA-used-as-lightyears with exact Special Relativity
 * transit calculations (Lorentz gamma, Earth time vs Ship proper time, kinetic energy in EJ)
 * over real NASA exoplanet distances from Room DB + verified nearest exoplanets.
 */
@HiltViewModel
class GalaxyMigrationViewModel @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService,
    private val geminiService: GeminiService,
    private val notary: BlockchainNotaryService,
    private val planetDao: DiscoveredPlanetDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(GalaxyUiState())
    val uiState: StateFlow<GalaxyUiState> = _uiState.asStateFlow()

    private data class ExoTargetSeed(val name: String, val distanceLy: Double, val source: String)

    // Verified NASA Exoplanet Archive nearest terrestrial/temperate targets
    private val verifiedFallbackTargets = listOf(
        ExoTargetSeed("Proxima Centauri b", 4.2465, "ESO / NASA Exoplanet Archive"),
        ExoTargetSeed("Tau Ceti e", 11.91, "NASA Exoplanet Archive"),
        ExoTargetSeed("TRAPPIST-1e", 40.66, "Spitzer / JWST / NASA"),
        ExoTargetSeed("Kepler-186f", 582.0, "NASA Kepler Mission"),
        ExoTargetSeed("Kepler-442b", 1206.0, "NASA Kepler Mission")
    )

    private var cachedSeeds: List<ExoTargetSeed> = verifiedFallbackTargets

    init {
        observeDiscoveredPlanets()
    }

    private fun observeDiscoveredPlanets() {
        viewModelScope.launch {
            planetDao.getDiscoveredPlanets().collectLatest { dbPlanets ->
                val dbSeeds = dbPlanets
                    .filter { it.distanceLy > 0.1f }
                    .map { ExoTargetSeed(it.name, it.distanceLy.toDouble(), it.telescopeSource) }
                cachedSeeds = (dbSeeds + verifiedFallbackTargets).distinctBy { it.name.lowercase() }
                val note = if (dbSeeds.isNotEmpty()) {
                    "${dbSeeds.size} exoplanete din baza ta locală + catalog verificat NASA"
                } else {
                    "Catalog verificat NASA (scanează în Exo-Surveyor pentru ținte noi)"
                }
                rebuildTransits(note)
            }
        }
    }

    fun updateCruiseVelocity(beta: Float) {
        val clamped = beta.coerceIn(0.05f, 0.90f)
        _uiState.update { it.copy(cruiseVelocityC = clamped) }
        rebuildTransits(_uiState.value.dataSourceNote)
    }

    fun updatePayloadMass(tons: Float) {
        val clamped = tons.coerceIn(10f, 10000f)
        _uiState.update { it.copy(payloadMassTons = clamped) }
        rebuildTransits(_uiState.value.dataSourceNote)
    }

    fun selectDestination(ship: ColonyShip) {
        _uiState.update { it.copy(selectedDestination = ship) }
    }

    private fun rebuildTransits(sourceNote: String) {
        val beta = _uiState.value.cruiseVelocityC.toDouble()
        val massKg = _uiState.value.payloadMassTons.toDouble() * 1000.0
        val c = 299792458.0
        val gamma = 1.0 / sqrt(1.0 - beta.pow(2.0))
        val kineticEnergyJ = (gamma - 1.0) * massKg * c.pow(2.0)
        val kineticEnergyEj = kineticEnergyJ / 1e18 // 1 EJ = 10^18 J (humanity uses ~600 EJ/year)

        val currentSelectedId = _uiState.value.selectedDestination?.id
        val computed = cachedSeeds.map { seed ->
            val earthYears = seed.distanceLy / beta
            val shipYears = earthYears / gamma
            ColonyShip(
                id = seed.name,
                name = seed.name,
                destination = seed.name,
                sourceLabel = seed.source,
                distanceLy = seed.distanceLy,
                earthTimeYears = earthYears,
                shipTimeYears = shipYears,
                lorentzGamma = gamma,
                kineticEnergyEj = kineticEnergyEj,
                status = "γ = ${"%.3f".format(gamma)} • ${"%.1f".format(shipYears)} ani bord"
            )
        }
        val selected = computed.find { it.id == currentSelectedId } ?: computed.firstOrNull()
        _uiState.update {
            it.copy(
                activeShips = computed,
                selectedDestination = selected,
                dataSourceNote = sourceNote
            )
        }
    }

    fun generateExpansionDirective() {
        val target = _uiState.value.selectedDestination ?: return
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzingExpansion = true) }

            val worldYearsEnergy = target.kineticEnergyEj / 600.0
            val prompt = """
                [FEZABILITATE MISIUNE INTERSTELARĂ RELATIVISTĂ]
                Țintă reală: ${target.destination} (Sursă: ${target.sourceLabel})
                Distanță reală: ${"%.2f".format(target.distanceLy)} ani-lumină
                Viteză de croazieră: ${"%.2f".format(state.cruiseVelocityC)} c (γ = ${"%.4f".format(target.lorentzGamma)})
                Masă sondă/navă: ${state.payloadMassTons.toInt()} tone metrice
                Timp măsurat pe Pământ: ${"%.2f".format(target.earthTimeYears)} ani
                Timp propriu la bord: ${"%.2f".format(target.shipTimeYears)} ani (economie dilatare: ${"%.2f".format(target.earthTimeYears - target.shipTimeYears)} ani)
                Energie cinetică relativistă minimă (fără frânare): ${"%.2f".format(target.kineticEnergyEj)} EJ (~${"%.1f".format(worldYearsEnergy)} ani de consum energetic global al omenirii)

                Explică riguros științific în limba română provocările inginerești reale (propulsie fuziune/laser-sail, scut împotriva prafului interstelar la ${"%.2f".format(state.cruiseVelocityC)}c, frânare la destinație și comunicații).
            """.trimIndent()

            try {
                val report = geminiService.generateContent(prompt, "ANA - INGINER AEROSPAȚIAL")
                val isError = report.startsWith("Eroare", ignoreCase = true) ||
                    report.startsWith("Error", ignoreCase = true) ||
                    report.contains("API Key", ignoreCase = true)
                _uiState.update { it.copy(isAnalyzingExpansion = false, missionDirective = report) }
                if (!isError) {
                    notary.notarizeDiscovery(
                        "INTERSTELLAR_PLAN",
                        "Target:${target.destination}|Dist:${"%.2f".format(target.distanceLy)}ly|v:${"%.2f".format(state.cruiseVelocityC)}c"
                    )
                    globalKnowledge.logEvent("GALAXY_HUB", "Relativistic transit computed for ${target.destination} @ ${"%.2f".format(state.cruiseVelocityC)}c", 3)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzingExpansion = false,
                        missionDirective = "Eroare analiză AI: ${e.message ?: "necunoscută"}"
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
