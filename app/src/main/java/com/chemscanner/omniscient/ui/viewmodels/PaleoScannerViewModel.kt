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
import kotlin.math.ln

data class PaleoEra(
    val name: String,
    val intervalMa: String,
    val ageMillions: Double,
    val description: String,
    val flora: List<String>,
    val fauna: List<String>,
    val o2Percent: Float,         // Paleoatmosphere O2 % (GEOCARBSULF)
    val co2Ppm: Int,              // Paleoatmosphere CO2 ppm
    val meanGlobalTempC: Float,   // °C
    val keyEvent: String
)

enum class RadiometricIsotope(val label: String, val halfLifeYears: Double, val unitLabel: String) {
    C14("Carbon-14 (¹⁴C → ¹⁴N)", 5730.0, "ani"),
    K40("Potasiu-40 (⁴⁰K → ⁴⁰Ar)", 1.248e9, "Ma"),
    U238("Uraniu-238 (²³⁸U → ²⁰⁶Pb)", 4.468e9, "Ma")
}

data class PaleoUiState(
    val currentEraIndex: Int = 2, // Cretacic default
    val eraData: List<PaleoEra> = emptyList(),
    val selectedIsotope: RadiometricIsotope = RadiometricIsotope.C14,
    val remainingParentPercent: Float = 50f,
    val calculatedAgeText: String = "5.730 ani",
    val isScanning: Boolean = false,
    val aiHistoricalReport: String? = null
)

/**
 * REAL PALEONTOLOGY & RADIOMETRIC DATING ATLAS VIEWMODEL.
 * Grounded in ICS (International Commission on Stratigraphy) geological periods,
 * GEOCARBSULF paleoatmosphere reconstructions, and exact exponential radiometric decay
 * t = -T_{1/2} * ln(N / N₀) / ln(2).
 */
@HiltViewModel
class PaleoScannerViewModel @Inject constructor(
    private val geminiService: GeminiService
) : ViewModel() {

    private val _uiState = MutableStateFlow(PaleoUiState())
    val uiState: StateFlow<PaleoUiState> = _uiState.asStateFlow()

    init {
        val eras = listOf(
            PaleoEra(
                name = "Holocen / Cuaternar",
                intervalMa = "2.58 – 0 Ma",
                ageMillions = 0.01,
                description = "Alternanță de glaciațiuni și perioade interglaciare; ascensiunea speciei Homo sapiens.",
                flora = listOf("Angiosperme moderne", "Păduri boreale", "Stepe graminee"),
                fauna = listOf("Homo sapiens", "Mamut lânos (extinct)", "Faună modernă"),
                o2Percent = 20.95f,
                co2Ppm = 420,
                meanGlobalTempC = 14.5f,
                keyEvent = "Tranziția neolitică și retragerea calotelor glaciare pleistocene."
            ),
            PaleoEra(
                name = "Neogen / Paleogen",
                intervalMa = "66 – 2.58 Ma",
                ageMillions = 23.0,
                description = "Diversificarea rapidă a mamiferelor și păsărilor după extincția K-Pg; extinderea savanelor.",
                flora = listOf("Graminee C4", "Păduri foioase"),
                fauna = listOf("Paraceratherium", "Megalodon", "Primele hominide"),
                o2Percent = 21.5f,
                co2Ppm = 500,
                meanGlobalTempC = 18.0f,
                keyEvent = "Formarea calotei glaciare antarctice și coliziunea Indiei cu Eurasia (Himalaya)."
            ),
            PaleoEra(
                name = "Cretacic",
                intervalMa = "145 – 66 Ma",
                ageMillions = 66.0,
                description = "Climat cald fără calote polare, nivelul mării foarte ridicat, apariția plantelor cu flori.",
                flora = listOf("Primele angiosperme", "Magnolii", "Conifere"),
                fauna = listOf("Tyrannosaurus rex", "Triceratops", "Mosasaurus"),
                o2Percent = 26.0f,
                co2Ppm = 1000,
                meanGlobalTempC = 22.0f,
                keyEvent = "Extincția K-Pg (66 Ma) — impactul asteroidului Chicxulub (strat de iridiu)."
            ),
            PaleoEra(
                name = "Jurasic",
                intervalMa = "201 – 145 Ma",
                ageMillions = 145.0,
                description = "Fragmentarea supercontinentului Pangeea; dominația sauropodelor gigante și apariția primelor păsări.",
                flora = listOf("Cicade", "Ginkgo", "Ferigi arborescente"),
                fauna = listOf("Brachiosaurus", "Allosaurus", "Archaeopteryx"),
                o2Percent = 24.0f,
                co2Ppm = 1700,
                meanGlobalTempC = 20.0f,
                keyEvent = "Deschiderea Oceanului Atlantic și radiația dinozaurilor teropode."
            ),
            PaleoEra(
                name = "Permian",
                intervalMa = "299 – 252 Ma",
                ageMillions = 252.0,
                description = "Supercontinentul Pangeea complet unit; interior arid și sinapside dominante.",
                flora = listOf("Glossopteris", "Conifere timpurii"),
                fauna = listOf("Dimetrodon", "Gorgonopsia", "Trilobiți tardivi"),
                o2Percent = 23.0f,
                co2Ppm = 900,
                meanGlobalTempC = 17.5f,
                keyEvent = "Marea Extincție Permian-Triasic (252 Ma) — vulcanismul Trappelor Siberiene (~90% specii marine)."
            ),
            PaleoEra(
                name = "Cambrian",
                intervalMa = "538.8 – 485.4 Ma",
                ageMillions = 539.0,
                description = "Explozia Cambriană — apariția aproape tuturor încrengăturilor animale moderne cu schelete mineralizate.",
                flora = listOf("Alge marine", "Cianobacterii"),
                fauna = listOf("Trilobiți", "Anomalocaris", "Hallucigenia"),
                o2Percent = 13.0f,
                co2Ppm = 4500,
                meanGlobalTempC = 21.0f,
                keyEvent = "Diversificarea rapidă a faunei marine (Shale-ul Burgess)."
            )
        )
        _uiState.update { it.copy(eraData = eras) }
        recomputeRadiometricAge()
    }

    fun changeEra(index: Int) {
        if (index in _uiState.value.eraData.indices) {
            _uiState.update { it.copy(currentEraIndex = index, aiHistoricalReport = null) }
        }
    }

    fun selectIsotope(isotope: RadiometricIsotope) {
        _uiState.update { it.copy(selectedIsotope = isotope) }
        recomputeRadiometricAge()
    }

    fun updateParentPercent(percent: Float) {
        _uiState.update { it.copy(remainingParentPercent = percent.coerceIn(0.5f, 99.5f)) }
        recomputeRadiometricAge()
    }

    private fun recomputeRadiometricAge() {
        val state = _uiState.value
        val fraction = (state.remainingParentPercent / 100.0).coerceIn(0.001, 0.999)
        // Exact radioactive decay law: t = -T_{1/2} * ln(N/N0) / ln(2)
        val ageYears = -state.selectedIsotope.halfLifeYears * ln(fraction) / ln(2.0)
        val formatted = when (state.selectedIsotope) {
            RadiometricIsotope.C14 -> "${"%,.0f".format(ageYears)} ani"
            RadiometricIsotope.K40, RadiometricIsotope.U238 -> "${"%.1f".format(ageYears / 1e6)} Ma"
        }
        _uiState.update { it.copy(calculatedAgeText = formatted) }
    }

    fun startDeepScan() {
        val era = _uiState.value.eraData.getOrNull(_uiState.value.currentEraIndex) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true) }
            val prompt = """
                Ești paleontolog și stratigraf. Oferă o sinteză științifică concisă (4-5 propoziții în română) pentru perioada geologică ${era.name} (${era.intervalMa}):
                - Atmosferă reconstruită: O₂ ≈ ${era.o2Percent}%, CO₂ ≈ ${era.co2Ppm} ppm, T medie ≈ ${era.meanGlobalTempC}°C
                - Floră/Faună: ${era.flora.joinToString(", ")} / ${era.fauna.joinToString(", ")}
                - Eveniment cheie: ${era.keyEvent}
                Explică ce metodă radiometrică (ex. U-Pb în zirconi sau Ar-Ar) este folosită real pentru datarea acestor strate.
            """.trimIndent()
            try {
                val report = geminiService.generateContent(prompt, "PALEONTOLOGIST")
                _uiState.update { it.copy(isScanning = false, aiHistoricalReport = report) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isScanning = false, aiHistoricalReport = "Eroare analiză AI: ${e.message ?: "verifică conexiunea"}.")
                }
            }
        }
    }
}
