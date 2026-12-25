package com.chemscanner.omniscient.ui.viewmodels

import android.content.Context
import android.graphics.Bitmap
import androidx.camera.core.ImageProxy
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.data.models.ScanHistory
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.MainRepository
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.PharmaGenomeService
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import com.chemscanner.omniscient.marrow.utils.ImageProcessing
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

/**
 * Molecular Scanner ViewModel — real Vision AI identification + Room persistence into Arhiva Akasha.
 */
@HiltViewModel
class ScannerViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val mainRepository: MainRepository,
    private val geminiService: GeminiService,
    private val ttsService: TextToSpeechService,
    private val notary: BlockchainNotaryService,
    private val pharmaService: PharmaGenomeService
) : ViewModel() {

    sealed class ScanState {
        object Idle : ScanState()
        object Processing : ScanState()
        data class Success(
            val scanId: Long,
            val chemicalName: String,
            val formula: String,
            val report: String
        ) : ScanState()
        data class Error(val message: String) : ScanState()
    }

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    private val _flashState = MutableStateFlow(false)
    val flashState: StateFlow<Boolean> = _flashState.asStateFlow()

    fun toggleFlash() {
        _flashState.update { !it }
    }

    fun analyzeFromBitmap(bitmap: Bitmap) {
        processImage(bitmap)
    }

    fun captureAndAnalyze(imageProxy: ImageProxy) {
        val bitmap = try {
            ImageProcessing.imageProxyToBitmap(imageProxy)
        } finally {
            imageProxy.close()
        }
        processImage(bitmap)
    }

    fun reportCaptureError(message: String) {
        _scanState.value = ScanState.Error(message)
    }

    private fun processImage(bitmap: Bitmap) {
        viewModelScope.launch {
            _scanState.value = ScanState.Processing
            ttsService.speak("Analizez imaginea pentru identificarea compusului chimic.")

            try {
                val prompt = """
                    Ești ANA, expert în Chimie Moleculară. Analizează această imagine (etichetă de produs, formulă chimică sau substanță).
                    1. Identifică denumirea chimică principală sau produsul vizibil.
                    2. Oferă formula moleculară (sau N/A dacă este un amestec).
                    3. Specifică riscul de toxicitate, utilizarea și precauțiile.
                    Răspunde exact pe un singur rând structurat: NUME | FORMULA | RAPORT.
                    Răspunde clar în limba română, fără informații inventate.
                """.trimIndent()

                val analysis = geminiService.analyzeImageWithPersona(bitmap, prompt, "ANA - CHEMIST").trim()
                if (analysis.isBlank()) {
                    throw IllegalStateException("Răspuns gol de la serviciul de analiză vizuală.")
                }

                val parts = analysis.split("|").map { it.trim().removeSurrounding("[", "]") }
                val name = parts.getOrNull(0)?.takeIf { it.isNotBlank() }?.take(80) ?: "Compus analizat"
                val formula = parts.getOrNull(1)?.takeIf { it.isNotBlank() }?.take(48) ?: "N/A"
                val report = when {
                    parts.size >= 3 -> parts.drop(2).joinToString(" | ").ifBlank { analysis }
                    else -> analysis
                }

                val savedPath = withContext(Dispatchers.IO) { saveBitmapLocally(bitmap) }
                val scanId = withContext(Dispatchers.IO) {
                    mainRepository.saveScanHistory(
                        ScanHistory(
                            chemicalName = name,
                            chemicalFormula = formula,
                            imagePath = savedPath,
                            scanDate = System.currentTimeMillis(),
                            resultDescription = report,
                            scanType = "MOLECULAR_VISION"
                        )
                    )
                }

                _scanState.value = ScanState.Success(
                    scanId = scanId,
                    chemicalName = name,
                    formula = formula,
                    report = report
                )

                pharmaService.analyzeDrug(name)
                globalKnowledge.logEvent("MOLECULAR_SCAN", "Identified: $name ($formula)", 5)
                notary.notarizeDiscovery("MOLECULAR_IDENTIFICATION", "Substance: $name | Formula: $formula")

                ttsService.speak("Identificare completă: $name. Formula: $formula.")
            } catch (e: Exception) {
                Timber.e(e, "Scanner Failure")
                _scanState.value = ScanState.Error("Eșec la identificarea vizuală: ${e.localizedMessage ?: "eroare de rețea"}")
                ttsService.speak("Nu am putut identifica structura moleculară. Încearcă din nou într-o lumină mai bună.")
            }
        }
    }

    private fun saveBitmapLocally(bitmap: Bitmap): String? {
        return try {
            val dir = File(context.filesDir, "scans")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "scan_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            file.absolutePath
        } catch (e: Exception) {
            Timber.w(e, "Failed to persist scanned image locally")
            null
        }
    }

    fun resetState() {
        _scanState.value = ScanState.Idle
    }
}
