package com.chemscanner.omniscient.ui.viewmodels

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.GenomicDataAsimilator
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import com.google.gson.JsonParser
import com.planetscanner.app.data.models.MicroFishResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

data class MicroFishUiState(
    val isScanning: Boolean = false,
    val result: MicroFishResult? = null,
    val realDnaSequence: String? = null,
    val ncbiDefinition: String? = null,
    val analysisReport: String? = null,
    val error: String? = null
)

/**
 * MICRO-FISH SCANNER v24.0 (ROBUST JSON VISION + LIVE NCBI GENBANK).
 * Eliminates fragile substring parsing and fake 0.9f fallback confidence.
 */
@HiltViewModel
class MicroFishViewModel @Inject constructor(
    private val ttsService: TextToSpeechService,
    private val geminiService: GeminiService,
    private val genomicAsimilator: GenomicDataAsimilator
) : ViewModel() {

    private val _uiState = MutableStateFlow(MicroFishUiState())
    val uiState: StateFlow<MicroFishUiState> = _uiState.asStateFlow()

    fun processMicroscopeImage(bitmap: Bitmap) {
        if (_uiState.value.isScanning) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    error = null,
                    result = null,
                    realDnaSequence = null,
                    ncbiDefinition = null,
                    analysisReport = null
                )
            }

            try {
                val visionPrompt = """
                    Analizează această imagine (microscopie, probă biologică sau organism).
                    Dacă imaginea NU prezintă un specimen biologic sau microscopic, precizează onest acest lucru cu species="Necunoscut" și confidence=0.0.
                    Răspunde STRICT cu un obiect JSON valid (fără markdown):
                    {
                      "species": "nume științific latin (ex: Escherichia coli) sau Necunoscut",
                      "health": "Optimal / Sub-optimal / Indeterminat",
                      "confidence": 0.0,
                      "anomaly": "observație morfologică/cromozomială în română sau null",
                      "notes": "descriere scurtă și onestă în limba română (2-3 propoziții)"
                    }
                """.trimIndent()

                val rawResponse = geminiService.analyzeImageWithPersona(bitmap, visionPrompt, "ANA - MICROBIOLOGIST")
                if (rawResponse.isBlank() || rawResponse.startsWith("Eroare", ignoreCase = true)) {
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            error = rawResponse.ifBlank { "Serviciul AI Vision nu a răspuns." }
                        )
                    }
                    return@launch
                }

                val parsed = parseVisionJson(rawResponse)
                val speciesName = parsed.species
                val shouldLookupNcbi = speciesName.isNotBlank() &&
                    !speciesName.equals("Necunoscut", ignoreCase = true) &&
                    !speciesName.equals("Unknown", ignoreCase = true) &&
                    parsed.confidence >= 0.25f

                val realRecord = if (shouldLookupNcbi) {
                    genomicAsimilator.fetchRealSequence(speciesName)
                } else {
                    null
                }

                val scanResult = MicroFishResult(
                    speciesName = speciesName.ifBlank { "Necunoscut" },
                    genomicMarkers = if (realRecord != null) listOf("NCBI:${realRecord.id}") else listOf("VISION_ONLY"),
                    healthStatus = parsed.health.ifBlank { "Indeterminat" },
                    confidence = parsed.confidence,
                    mutationDetected = !parsed.anomaly.isNullOrBlank(),
                    anomalyDescription = parsed.anomaly
                )

                val reportText = buildString {
                    if (parsed.notes.isNotBlank()) appendLine(parsed.notes)
                    if (realRecord != null) {
                        append("Referință NCBI GenBank #${realRecord.id}: ${realRecord.definition}")
                    } else if (shouldLookupNcbi) {
                        append("Nu a fost găsită o secvență GenBank exactă pentru \"$speciesName\" (sau offline).")
                    }
                }.trim()

                _uiState.update {
                    it.copy(
                        isScanning = false,
                        result = scanResult,
                        realDnaSequence = realRecord?.sequence?.take(600),
                        ncbiDefinition = realRecord?.definition,
                        analysisReport = reportText
                    )
                }

                ttsService.speak("Analiză finalizată. Specimen: ${scanResult.speciesName}.")
            } catch (e: Exception) {
                Timber.e(e, "MicroFish vision error")
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        error = "Eșec analiză vizuală: ${e.localizedMessage ?: "eroare necunoscută"}"
                    )
                }
            }
        }
    }

    private data class ParsedVision(
        val species: String,
        val health: String,
        val confidence: Float,
        val anomaly: String?,
        val notes: String
    )

    private fun parseVisionJson(raw: String): ParsedVision {
        val cleaned = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            try {
                val obj = JsonParser.parseString(cleaned.substring(start, end + 1)).asJsonObject
                val species = obj.get("species")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
                val health = obj.get("health")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
                val conf = obj.get("confidence")?.takeIf { !it.isJsonNull }?.asFloat?.coerceIn(0f, 1f) ?: 0f
                val anomaly = obj.get("anomaly")?.takeIf { !it.isJsonNull }?.asString?.trim()
                    ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                val notes = obj.get("notes")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
                return ParsedVision(species, health, conf, anomaly, notes)
            } catch (e: Exception) {
                Timber.w(e, "MicroFish JSON parse fallback to raw text")
            }
        }
        return ParsedVision(
            species = "Necunoscut",
            health = "Indeterminat",
            confidence = 0f,
            anomaly = null,
            notes = raw.trim()
        )
    }

    fun resetScanner() {
        _uiState.value = MicroFishUiState()
    }
}
