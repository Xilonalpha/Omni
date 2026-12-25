package com.chemscanner.omniscient.ui.viewmodels

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.LocalNeuralEngine
import com.chemscanner.omniscient.marrow.services.ShadowMeshService
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

data class BioAgeUiState(
    val isScanning: Boolean = false,
    val faceMeshActive: Boolean = false,
    val biologicalAge: Int? = null,
    val aiBioReport: String? = null,
    val errorMessage: String? = null,
    val analysisMode: String = "STANDBY",
    val statusMessage: String = "Pregătit pentru analiză vizuală facială.",
    // Neither the local nor the cloud path uses a validated clinical biomarker model.
    val isEstimateOnly: Boolean = true
)

/**
 * BIO-AGE CHRONOS v30.0 (HONEST VISUAL AI BIO-ANALYTICS).
 * Zero fabricated fallback ages, strict age-tag parsing, local stealth priority.
 */
@HiltViewModel
class BioAgeChronosViewModel @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val geminiService: GeminiService,
    private val localNeuralEngine: LocalNeuralEngine,
    private val shadowMesh: ShadowMeshService,
    private val ttsService: TextToSpeechService,
    private val notary: BlockchainNotaryService
) : ViewModel() {

    private val _uiState = MutableStateFlow(BioAgeUiState())
    val uiState: StateFlow<BioAgeUiState> = _uiState.asStateFlow()

    fun startBioScan(faceBitmap: Bitmap?) {
        if (_uiState.value.isScanning) return

        if (faceBitmap == null) {
            _uiState.update {
                it.copy(
                    isScanning = false,
                    faceMeshActive = false,
                    errorMessage = "Nu s-a capturat nicio imagine validă."
                )
            }
            return
        }

        viewModelScope.launch {
            val isStealth = globalKnowledge.shadowMeshStatus.value.isDarkRelayActive
            _uiState.update {
                it.copy(
                    isScanning = true,
                    faceMeshActive = true,
                    biologicalAge = null,
                    aiBioReport = null,
                    errorMessage = null,
                    analysisMode = if (isStealth) "LOCAL_STEALTH" else "CLOUD_VISION_AI",
                    statusMessage = if (isStealth) {
                        "Mod Stealth activ — procesare exclusiv pe dispozitiv..."
                    } else {
                        "Analiză vizuală AI în curs..."
                    }
                )
            }

            if (isStealth) {
                performLocalBioAnalysis(faceBitmap)
            } else {
                performCloudBioAnalysis(faceBitmap)
            }
        }
    }

    private suspend fun performLocalBioAnalysis(faceBitmap: Bitmap) {
        try {
            val prompt = """
                Examine this image for visible facial cues (skin texture, fatigue signs, lighting quality).
                If a human face is clearly visible, include a single line in the exact format:
                ESTIMATED_AGE: <integer between 1 and 110>
                If no face is clearly visible, write:
                ESTIMATED_AGE: N/A
                Then provide a brief, honest visual observation in Romanian. Clearly note this is only a visual estimate, not a medical diagnosis.
            """.trimIndent()

            val result = localNeuralEngine.analyzeImageLocal(faceBitmap, prompt)
            if (result.isBlank()) {
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        faceMeshActive = false,
                        errorMessage = "Motorul local nu a produs un răspuns. Verificați dacă un model GGUF este încărcat."
                    )
                }
                return
            }

            val estimatedAge = extractValidatedAge(result)
            _uiState.update {
                it.copy(
                    isScanning = false,
                    faceMeshActive = false,
                    biologicalAge = estimatedAge,
                    aiBioReport = result.trim(),
                    statusMessage = if (estimatedAge != null) {
                        "Analiză locală finalizată (estimare vizuală AI)."
                    } else {
                        "Analiză locală finalizată — fără o vârstă numerică estimată."
                    }
                )
            }
            notary.notarizeDiscovery("BIO_LOCAL_SCAN", "Local visual scan completed. Age=${estimatedAge ?: "N/A"}")
        } catch (e: Exception) {
            Timber.e(e, "Local bio-age analysis failed")
            _uiState.update {
                it.copy(
                    isScanning = false,
                    faceMeshActive = false,
                    errorMessage = "Eroare motor local: ${e.message ?: "necunoscută"}"
                )
            }
        }
    }

    private suspend fun performCloudBioAnalysis(faceBitmap: Bitmap) {
        try {
            val rawPrompt = """
                Analyze this photo carefully.
                1) First verify whether a human face is clearly visible.
                2) If a face is clearly visible, output on the first line strictly:
                   ESTIMATED_AGE: <integer between 1 and 110>
                   If no clear face is visible, output strictly:
                   ESTIMATED_AGE: N/A
                3) Below that, give a concise, honest visual wellness observation in Romanian (visible fatigue indicators, lighting/image quality, practical hydration/sleep tips). Do NOT fabricate clinical or epigenetic measurements.
            """.trimIndent()

            val securedPrompt = shadowMesh.secureAiPrompt(rawPrompt)
            val analysis = geminiService.analyzeImageWithPersona(
                faceBitmap,
                securedPrompt,
                "ANA - VISUAL WELLNESS ANALYST"
            )

            if (analysis.isBlank() || analysis.startsWith("Eroare", ignoreCase = true)) {
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        faceMeshActive = false,
                        errorMessage = analysis.ifBlank { "Serviciul AI nu a returnat niciun rezultat." }
                    )
                }
                return
            }

            val estimatedAge = extractValidatedAge(analysis)
            _uiState.update {
                it.copy(
                    isScanning = false,
                    faceMeshActive = false,
                    biologicalAge = estimatedAge,
                    aiBioReport = analysis.trim(),
                    statusMessage = if (estimatedAge != null) {
                        "Analiză vizuală AI finalizată."
                    } else {
                        "Analiză finalizată — nu s-a detectat o vârstă numerică clară."
                    }
                )
            }

            notary.notarizeDiscovery("BIO_VISUAL_SCAN", "Visual AI scan complete. Age=${estimatedAge ?: "N/A"}")
            if (estimatedAge != null) {
                ttsService.speak("Analiză vizuală finalizată. Estimare orientativă: $estimatedAge ani.")
            } else {
                ttsService.speak("Analiză vizuală finalizată.")
            }
        } catch (e: Exception) {
            Timber.e(e, "Cloud bio-age analysis failed")
            _uiState.update {
                it.copy(
                    isScanning = false,
                    faceMeshActive = false,
                    errorMessage = "Eroare conexiune AI: ${e.message ?: "Verificați conexiunea la internet."}"
                )
            }
        }
    }

    private fun extractValidatedAge(text: String): Int? {
        val explicitRegex = Regex("""(?i)ESTIMATED_AGE\s*[:=]\s*(\d{1,3})""")
        val explicitMatch = explicitRegex.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (explicitMatch != null && explicitMatch in 1..110) {
            return explicitMatch
        }

        val romanianAgeRegex = Regex("""(?i)(?:vârst[aă]|estimat[aă]|age)\D{0,18}(\d{1,3})\s*(?:ani|years)?""")
        val fallbackMatch = romanianAgeRegex.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return fallbackMatch?.takeIf { it in 1..110 }
    }

    fun resetScanner() {
        _uiState.value = BioAgeUiState()
    }
}
