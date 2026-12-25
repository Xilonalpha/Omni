package com.chemscanner.omniscient.ui.viewmodels

import android.graphics.BitmapFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.data.dao.DiscoveredPlanetDao
import com.chemscanner.omniscient.marrow.data.models.DiscoveredPlanetEntity
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.GeminiVisionService
import com.chemscanner.omniscient.marrow.services.PlanetarySpectroscopyService
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import com.planetscanner.app.data.models.ExoCreature
import com.planetscanner.app.data.models.Planet
import com.planetscanner.app.data.repository.PlanetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import kotlin.math.pow

/**
 * PLANETARY SURFACE & SPECTROSCOPY SCANNER VIEWMODEL.
 * Loads real discovered NASA exoplanets from Room DB + verified Solar System planets,
 * performs real NASA Fact Sheet / NASA TAP spectroscopic lookup, and notarizes locally (SHA-256).
 */
@HiltViewModel
class PlanetScannerViewModel @Inject constructor(
    private val planetRepository: PlanetRepository,
    private val geminiVisionService: GeminiVisionService,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService,
    private val discoveredPlanetDao: DiscoveredPlanetDao,
    private val spectroscopyService: PlanetarySpectroscopyService,
    private val notary: BlockchainNotaryService
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlanetScannerUiState())
    val uiState: StateFlow<PlanetScannerUiState> = _uiState.asStateFlow()

    init {
        loadAvailableTargets()
        observeDynamicScanResults()
    }

    private fun observeDynamicScanResults() {
        viewModelScope.launch {
            globalKnowledge.latestPlanetaryScan.collectLatest { report ->
                if (report.isNotBlank() && _uiState.value.isBiopsyInProgress) {
                    _uiState.update {
                        it.copy(
                            aiBiopsyReport = report,
                            isBiopsyInProgress = false,
                            geologicalDiscovery = "Analiză NASA finalizată"
                        )
                    }
                }
            }
        }
    }

    private fun loadAvailableTargets() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val solarPlanets = planetRepository.getSolarSystemPlanets()
            val discoveries = discoveredPlanetDao.getDiscoveredPlanets().first()
            val exoPlanets = discoveries.map { entityToPlanet(it) }
            val allTargets = (exoPlanets + solarPlanets).distinctBy { it.name.lowercase() }
            val initial = exoPlanets.lastOrNull()
                ?: solarPlanets.find { it.name.equals("Marte", ignoreCase = true) }
                ?: solarPlanets.firstOrNull()

            _uiState.update {
                it.copy(
                    availablePlanets = allTargets,
                    detectedPlanet = it.detectedPlanet ?: initial,
                    isLoading = false
                )
            }
        }
    }

    private fun entityToPlanet(entity: DiscoveredPlanetEntity): Planet {
        return Planet(
            id = entity.name,
            name = entity.name,
            type = entity.type,
            mass = entity.radius.toDouble().pow(3.0) * 0.8,
            gravity = entity.gravity.toDouble(),
            radius = entity.radius.toDouble() * 6371.0,
            temperature = entity.temperature.toDouble(),
            atmosphere = entity.resources,
            layers = emptyList(),
            summary = "NASA Exoplanet Archive • Distanță ${"%.1f".format(entity.distanceLy)} ly • Sursă: ${entity.telescopeSource}",
            hasMagneticField = entity.gravity > 0.5f
        )
    }

    fun selectPlanet(planet: Planet) {
        _uiState.update {
            it.copy(
                detectedPlanet = planet,
                aiBiopsyReport = null,
                transmissionHash = null,
                isBiopsyInProgress = false
            )
        }
    }

    fun loadSpecificPlanet(name: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val entity = discoveredPlanetDao.getByName(name)
            val resolved = if (entity != null) {
                entityToPlanet(entity)
            } else {
                planetRepository.getSolarSystemPlanets().find { it.name.equals(name, ignoreCase = true) }
            }
            if (resolved != null) {
                _uiState.update {
                    it.copy(
                        detectedPlanet = resolved,
                        aiBiopsyReport = null,
                        transmissionHash = null
                    )
                }
            }
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    fun runGeologicalBiopsy() {
        val planet = _uiState.value.detectedPlanet ?: return
        _uiState.update {
            it.copy(
                isBiopsyInProgress = true,
                aiBiopsyReport = null,
                transmissionHash = null
            )
        }
        spectroscopyService.initiateDeepScan(planet.name)
    }

    fun transmitDataToNasa() {
        val planet = _uiState.value.detectedPlanet ?: return
        val report = _uiState.value.aiBiopsyReport ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isTransmitting = true) }
            val hash = notary.notarizeDiscovery(
                "PLANET_SCAN_RECORD",
                "Planet:${planet.name}|Temp:${planet.temperature.toInt()}C|Summary:${report.take(120)}"
            )
            _uiState.update {
                it.copy(
                    isTransmitting = false,
                    transmissionHash = hash,
                    anomalyLog = "Raport notarizat criptografic local (SHA-256): ${hash.take(16)}"
                )
            }
            ttsService.speak("Raportul pentru ${planet.name} a fost notarizat local.")
        }
    }

    fun scanPlanetImage(imageFile: File) {
        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            try {
                val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath)
                if (bitmap != null) {
                    val visionAnalysis = geminiVisionService.getChemicalDataFromImage(
                        bitmap,
                        "Analizează imaginea capturată (suprafață, minerale, structură geologică sau obiect vizual) în limba română, strict pe baza a ceea ce se observă real."
                    )
                    if (!visionAnalysis.isNullOrBlank()) {
                        val matchedSolarPlanet = planetRepository.getSolarSystemPlanets().find { p ->
                            visionAnalysis.contains(p.name, ignoreCase = true)
                        }
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                anomalyLog = visionAnalysis,
                                aiBiopsyReport = visionAnalysis,
                                detectedPlanet = matchedSolarPlanet ?: state.detectedPlanet
                            )
                        }
                        return@launch
                    }
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        anomalyLog = "Nu s-a putut extrage analiza vizuală din imaginea capturată."
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        ttsService.stop()
    }
}

data class PlanetScannerUiState(
    val isLoading: Boolean = false,
    val availablePlanets: List<Planet> = emptyList(),
    val detectedPlanet: Planet? = null,
    val rawAiResponse: String? = null,
    val error: String? = null,
    val anomalyLog: String? = null,
    val isBiopsyInProgress: Boolean = false,
    val biopsyProgress: Float = 0f,
    val detectedCreature: ExoCreature? = null,
    val aiBiopsyReport: String? = null,
    val geologicalDiscovery: String? = null,
    val isTransmitting: Boolean = false,
    val transmissionHash: String? = null
)
