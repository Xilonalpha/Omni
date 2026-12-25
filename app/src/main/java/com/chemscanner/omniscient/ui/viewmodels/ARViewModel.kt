package com.chemscanner.omniscient.ui.viewmodels

import android.graphics.Bitmap
import android.graphics.Color
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.services.BioOpticalScanner
import com.chemscanner.omniscient.marrow.services.BlockchainNotaryService
import com.chemscanner.omniscient.ui.ar.ARMode
import com.chemscanner.omniscient.ui.ar.InteractionMode
import com.chemscanner.omniscient.ui.ar.ObjectRenderer
import com.google.ar.core.Anchor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import javax.inject.Inject

data class ARTelemetryState(
    val deviceAzimuthDeg: Float = 0f,
    val devicePitchDeg: Float = 0f,
    val isScanning: Boolean = false,
    val lastSpectralAnalysis: String? = null,
    val lastNotaryHash: String? = null,
    val statusMessage: String? = null
)

@HiltViewModel
class ARViewModel @Inject constructor(
    private val blockchainNotary: BlockchainNotaryService,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val bioOpticalScanner: BioOpticalScanner
) : ViewModel() {

    private val _currentMode = MutableLiveData(ARMode.STRUCTURE)
    val currentMode: LiveData<ARMode> = _currentMode

    private val _interactionMode = MutableLiveData(InteractionMode.ROTATE)
    val interactionMode: LiveData<InteractionMode> = _interactionMode

    private val _telemetry = MutableStateFlow(ARTelemetryState())
    val telemetry: StateFlow<ARTelemetryState> = _telemetry.asStateFlow()

    private var objectRenderer: ObjectRenderer? = null

    init {
        observeSpectralSync()
    }

    private fun observeSpectralSync() {
        viewModelScope.launch {
            globalKnowledge.spectralHexColor.collect { hex ->
                try {
                    val parsed = Color.parseColor(hex)
                    val r = Color.red(parsed) / 255f
                    val g = Color.green(parsed) / 255f
                    val b = Color.blue(parsed) / 255f
                    objectRenderer?.updateXilonAura(floatArrayOf(r, g, b, 1.0f))
                } catch (e: Exception) {
                    Timber.v(e, "ARViewModel: invalid hex color $hex")
                }
            }
        }
    }

    fun attachRenderer(renderer: ObjectRenderer) {
        this.objectRenderer = renderer
    }

    fun updateDeviceOrientation(azimuthDeg: Float, pitchDeg: Float) {
        _telemetry.update { it.copy(deviceAzimuthDeg = azimuthDeg, devicePitchDeg = pitchDeg) }
    }

    fun setARMode(mode: ARMode) {
        _currentMode.value = mode
        globalKnowledge.logEvent("AR_CORE", "Mode changed to: $mode", 2)
    }

    fun setInteractionMode(mode: InteractionMode) {
        _interactionMode.value = mode
    }

    fun handleRotation(anchor: Anchor, delta: Float) {
        objectRenderer?.onRotate(anchor, delta)
    }

    fun analyzeRealCameraFrame(bitmap: Bitmap) {
        viewModelScope.launch {
            _telemetry.update { it.copy(isScanning = true, statusMessage = "Analiză spectrală pe captura reală...") }
            try {
                val result = bioOpticalScanner.analyzeSpectrum(bitmap)
                _telemetry.update {
                    it.copy(
                        isScanning = false,
                        lastSpectralAnalysis = result,
                        statusMessage = "Analiză spectrală completă (${bitmap.width}×${bitmap.height}px)"
                    )
                }
            } catch (e: Exception) {
                Timber.e(e, "ARViewModel: Spectral scan error")
                _telemetry.update {
                    it.copy(isScanning = false, statusMessage = "Eroare analiză spectrală: ${e.message}")
                }
            }
        }
    }

    fun captureARScreenshot(bitmap: Bitmap) {
        viewModelScope.launch {
            val timestamp = System.currentTimeMillis()
            val mode = _currentMode.value ?: ARMode.STRUCTURE
            try {
                val imageDigest = withContext(Dispatchers.Default) {
                    val stream = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.PNG, 90, stream)
                    val bytes = stream.toByteArray()
                    MessageDigest.getInstance("SHA-256")
                        .digest(bytes)
                        .joinToString("") { "%02x".format(it) }
                }
                val metadata = "AR_CAPTURE | Time=$timestamp | Mode=$mode | Res=${bitmap.width}x${bitmap.height} | FrameSHA256=$imageDigest"
                val txHash = blockchainNotary.notarizeDiscovery("AKASHA_AR_CAPTURE", metadata)
                globalKnowledge.logEvent("AR_CORE", "Real frame notarized (SHA-256: ${txHash.take(12)}...)", 4)
                _telemetry.update {
                    it.copy(
                        lastNotaryHash = txHash,
                        statusMessage = "Cadru real notarizat local SHA-256: ${txHash.take(16)}..."
                    )
                }
            } catch (e: Exception) {
                Timber.e(e, "AR Notarization Failure")
                _telemetry.update { it.copy(statusMessage = "Eroare notarizare: ${e.message}") }
            }
        }
    }

    fun clearAnalysis() {
        _telemetry.update { it.copy(lastSpectralAnalysis = null) }
    }
}
