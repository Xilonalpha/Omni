package com.chemscanner.omniscient.marrow.services

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.MasterLockState
import com.chemscanner.omniscient.marrow.repository.VoiceMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import org.json.JSONObject
import timber.log.Timber
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

enum class VoiceLoopState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    PERMISSION_REQUIRED,
    UNAVAILABLE,
    ERROR
}

data class VoiceTurnEvent(
    val userText: String,
    val aiReply: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * THE SENTIENT MASTER VOICE MANAGER v4.0 (TRUE HANDS-FREE CHATGPT-STYLE VOICE LOOP).
 *
 * Continuous zero-touch loop:
 * Listen -> Live partial transcript -> Think (with multi-turn memory) -> Speak via TTS -> Auto-resume listening.
 *
 * Fixes:
 * - Prevents mic restart while AI is thinking (eliminates ERROR_RECOGNIZER_BUSY race condition).
 * - Destroys and recreates SpeechRecognizer automatically on busy/client/audio errors.
 * - Emits live state, partial transcripts, and completed voice turns to AiAssistantViewModel.
 */
@Singleton
class MasterVoiceManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val ttsService: TextToSpeechService,
    private val neuralLattice: XilonNeuralLatticeService,
    private val bioBridge: BioBridgeService,
    private val securityService: BiometricSecurityService,
    private val realSignalGateway: RealSignalGateway,
    private val systemAuthority: AndroidSystemAuthority
) : RecognitionListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null

    private val isListening = AtomicBoolean(false)
    private val isAnaTalking = AtomicBoolean(false)
    private val isThinking = AtomicBoolean(false)
    private val isHandsFreeEnabled = AtomicBoolean(true)

    private var lastRmsValue: Float = 0f
    private var activeDialogueJob: Job? = null
    private var pendingRestartRunnable: Runnable? = null

    private val voiceHistoryLock = Any()
    private val voiceHistory = ArrayDeque<Pair<String, String>>()
    private val maxHistoryEntries = 10

    private val _voiceLoopState = MutableStateFlow(VoiceLoopState.IDLE)
    val voiceLoopState: StateFlow<VoiceLoopState> = _voiceLoopState.asStateFlow()

    private val _livePartialText = MutableStateFlow("")
    val livePartialText: StateFlow<String> = _livePartialText.asStateFlow()

    private val _lastErrorMessage = MutableStateFlow<String?>(null)
    val lastErrorMessage: StateFlow<String?> = _lastErrorMessage.asStateFlow()

    private val _voiceTurnEvents = MutableSharedFlow<VoiceTurnEvent>(extraBufferCapacity = 16)
    val voiceTurnEvents: SharedFlow<VoiceTurnEvent> = _voiceTurnEvents.asSharedFlow()

    private fun buildRecognizerIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ro-RO")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ro-RO")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
    }

    init {
        observeAnaSpeech()
    }

    private fun observeAnaSpeech() {
        scope.launch {
            var wasSpeaking = false
            ttsService.isSpeaking.collectLatest { speaking ->
                isAnaTalking.set(speaking)
                if (speaking) {
                    wasSpeaking = true
                    stopListeningInternal()
                    _voiceLoopState.value = VoiceLoopState.SPEAKING
                } else {
                    if (wasSpeaking && isHandsFreeEnabled.get() && !isThinking.get()) {
                        delay(380)
                        if (!isAnaTalking.get() && !isThinking.get() && isHandsFreeEnabled.get()) {
                            startListening()
                        }
                    } else if (!isListening.get() && !isThinking.get()) {
                        _voiceLoopState.value = VoiceLoopState.IDLE
                    }
                    wasSpeaking = false
                }
            }
        }
    }

    fun seedConversationHistory(history: List<Pair<String, String>>) {
        synchronized(voiceHistoryLock) {
            voiceHistory.clear()
            history.takeLast(maxHistoryEntries).forEach { voiceHistory.addLast(it) }
        }
    }

    fun clearConversationHistory() {
        synchronized(voiceHistoryLock) {
            voiceHistory.clear()
        }
    }

    fun enableHandsFreeAndListen() {
        isHandsFreeEnabled.set(true)
        _lastErrorMessage.value = null
        ttsService.stop()
        isAnaTalking.set(false)
        startListening()
    }

    fun pauseHandsFree() {
        isHandsFreeEnabled.set(false)
        cancelPendingRestart()
        activeDialogueJob?.cancel()
        isThinking.set(false)
        ttsService.stop()
        stopListeningInternal(destroyInstance = true)
        _livePartialText.value = ""
        _voiceLoopState.value = VoiceLoopState.IDLE
        globalKnowledge.updateVoiceMode(VoiceMode.SILENT)
    }

    fun startListening() {
        if (!isHandsFreeEnabled.get()) return
        if (isAnaTalking.get() || isThinking.get() || isListening.get()) return

        val hasMicPermission = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMicPermission) {
            Timber.d("MasterVoiceManager: RECORD_AUDIO not granted yet, skipping startListening")
            _voiceLoopState.value = VoiceLoopState.PERMISSION_REQUIRED
            _lastErrorMessage.value = "Permisiunea de microfon este necesară pentru conversația vocală."
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Timber.w("MasterVoiceManager: Speech recognition is not available on this device")
            _voiceLoopState.value = VoiceLoopState.UNAVAILABLE
            _lastErrorMessage.value = "Serviciul Google Speech Recognition nu este disponibil pe dispozitiv."
            return
        }

        cancelPendingRestart()
        mainHandler.post {
            if (!isHandsFreeEnabled.get() || isAnaTalking.get() || isThinking.get() || isListening.get()) {
                return@post
            }
            try {
                if (speechRecognizer == null) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)?.apply {
                        setRecognitionListener(this@MasterVoiceManager)
                    }
                }
                val recognizer = speechRecognizer
                if (recognizer == null) {
                    isListening.set(false)
                    _voiceLoopState.value = VoiceLoopState.UNAVAILABLE
                    Timber.w("MasterVoiceManager: SpeechRecognizer instance could not be created")
                    return@post
                }
                isListening.set(true)
                _lastErrorMessage.value = null
                _livePartialText.value = ""
                _voiceLoopState.value = VoiceLoopState.LISTENING
                realSignalGateway.pauseAcousticMonitoring()
                recognizer.startListening(buildRecognizerIntent())
                globalKnowledge.updateVoiceMode(VoiceMode.ACTIVE)
            } catch (e: Exception) {
                isListening.set(false)
                Timber.e(e, "Start Listening Fault: ${e.message}")
                destroyRecognizerOnMain()
                scheduleListeningRestart(1200L)
            }
        }
    }

    private fun stopListeningInternal(destroyInstance: Boolean = false) {
        isListening.set(false)
        cancelPendingRestart()
        mainHandler.post {
            try {
                speechRecognizer?.cancel()
                if (destroyInstance) {
                    speechRecognizer?.destroy()
                    speechRecognizer = null
                }
            } catch (e: Exception) {
                Timber.e(e, "Stop listening fault")
                if (destroyInstance) speechRecognizer = null
            }
        }
    }

    private fun destroyRecognizerOnMain() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        } finally {
            speechRecognizer = null
        }
    }

    private fun cancelPendingRestart() {
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRestartRunnable = null
    }

    private fun scheduleListeningRestart(delayMs: Long) {
        if (!isHandsFreeEnabled.get()) return
        cancelPendingRestart()
        val runnable = Runnable {
            pendingRestartRunnable = null
            if (isHandsFreeEnabled.get() && !isAnaTalking.get() && !isThinking.get() && !isListening.get()) {
                startListening()
            }
        }
        pendingRestartRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    override fun onPartialResults(partialResults: Bundle?) {
        val partial = partialResults
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.trim()
        if (!partial.isNullOrBlank()) {
            _livePartialText.value = partial
        }
    }

    override fun onResults(results: Bundle?) {
        isListening.set(false)
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val text = matches?.firstOrNull()?.trim().orEmpty()

        realSignalGateway.resumeAcousticMonitoring()
        _livePartialText.value = ""

        if (text.isNotBlank()) {
            processMasterVoice(text)
        } else if (isHandsFreeEnabled.get() && !isAnaTalking.get() && !isThinking.get()) {
            scheduleListeningRestart(400L)
        }
    }

    fun processMasterVoice(text: String) {
        val cleanInput = text.trim()
        if (cleanInput.isBlank()) {
            scheduleListeningRestart(400L)
            return
        }
        val lowerText = cleanInput.lowercase(Locale.ROOT)

        if (globalKnowledge.lockState.value == MasterLockState.VOICE_RECOGNITION_PENDING) {
            val frequencyProxy = 80f + (lastRmsValue * 10f).coerceIn(0f, 170f)
            securityService.verifyVoiceSignature(cleanInput, frequencyProxy)
        }

        // Logică de confirmare acțiuni
        val pendingAction = globalKnowledge.voiceState.value.pendingAction
        if (pendingAction != null) {
            if (lowerText.contains("da") || lowerText.contains("confirm")) {
                if (pendingAction.module == "BIO_BRIDGE") {
                    bioBridge.executeSynthesis(pendingAction.id.removePrefix("SYNTH_"))
                }
                globalKnowledge.clearPendingAction()
                ttsService.speak("Confirmat, Xilon. Am executat acțiunea.")
                return
            }
        }

        // Comenzi instant de oprire vorbire
        if (lowerText == "taci" || lowerText == "stop" || lowerText == "oprește-te" || lowerText == "opreste-te") {
            ttsService.stop()
            isThinking.set(false)
            _voiceLoopState.value = VoiceLoopState.IDLE
            if (isHandsFreeEnabled.get()) {
                scheduleListeningRestart(600L)
            }
            return
        }

        // Generăm dialog prin motorul conversațional ANA cu memorie multi-turn
        generateSovereignDialogue(cleanInput)
    }

    private fun generateSovereignDialogue(userInput: String) {
        activeDialogueJob?.cancel()
        isThinking.set(true)
        _voiceLoopState.value = VoiceLoopState.THINKING

        activeDialogueJob = scope.launch {
            try {
                val historySnapshot = synchronized(voiceHistoryLock) {
                    voiceHistory.toList()
                }
                val response = neuralLattice.computeSovereignIntelligence(
                    prompt = userInput,
                    conversationHistory = historySnapshot,
                    isVoiceMode = true
                )

                val cleanResponse = extractAndExecuteAction(response).trim()
                if (cleanResponse.isNotBlank()) {
                    synchronized(voiceHistoryLock) {
                        voiceHistory.addLast("user" to userInput)
                        voiceHistory.addLast("assistant" to cleanResponse)
                        while (voiceHistory.size > maxHistoryEntries) {
                            voiceHistory.removeFirst()
                        }
                    }
                    _voiceTurnEvents.tryEmit(VoiceTurnEvent(userText = userInput, aiReply = cleanResponse))
                    isThinking.set(false)
                    ttsService.speak(cleanResponse)

                    // Siguranță: dacă TTS nu pornește din orice motiv (ex. motor TTS dezactivat), reluăm ascultarea automat
                    delay(700)
                    if (!ttsService.isSpeaking.value && isHandsFreeEnabled.get() && !isThinking.get()) {
                        startListening()
                    }
                } else {
                    isThinking.set(false)
                    if (isHandsFreeEnabled.get()) {
                        scheduleListeningRestart(500L)
                    }
                }
            } catch (e: CancellationException) {
                isThinking.set(false)
            } catch (e: Exception) {
                Timber.e(e, "Sovereign Dialogue Error")
                isThinking.set(false)
                _lastErrorMessage.value = "Eroare răspuns ANA: ${e.message}"
                if (isHandsFreeEnabled.get()) {
                    scheduleListeningRestart(1000L)
                }
            }
        }
    }

    private fun extractAndExecuteAction(response: String): String {
        return try {
            val startIdx = response.indexOf("{")
            val endIdx = response.lastIndexOf("}")

            if (startIdx != -1 && endIdx != -1 && endIdx > startIdx) {
                val jsonStr = response.substring(startIdx, endIdx + 1)
                val json = JSONObject(jsonStr)
                if (!json.has("action")) return response
                val action = json.getString("action")
                val paramsObj = json.optJSONObject("params")

                val params = mutableMapOf<String, String>()
                paramsObj?.keys()?.forEach { key -> params[key] = paramsObj.getString(key) }

                mainHandler.post { systemAuthority.executeAction(action, params) }

                (response.substring(0, startIdx).trim() + " " + response.substring(endIdx + 1).trim()).trim()
            } else {
                response
            }
        } catch (_: Exception) {
            response
        }
    }

    override fun onRmsChanged(rmsdB: Float) {
        lastRmsValue = rmsdB
    }

    override fun onError(error: Int) {
        isListening.set(false)
        realSignalGateway.resumeAcousticMonitoring()
        _livePartialText.value = ""

        if (!isHandsFreeEnabled.get() || isAnaTalking.get() || isThinking.get()) {
            return
        }

        when (error) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                // Liniște normală — reluăm ascultarea rapid, fără a întrerupe experiența hands-free
                scheduleListeningRestart(350L)
            }
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_CLIENT,
            SpeechRecognizer.ERROR_AUDIO -> {
                Timber.w("MasterVoiceManager recoverable recognizer error=$error, recreating instance")
                mainHandler.post { destroyRecognizerOnMain() }
                scheduleListeningRestart(1100L)
            }
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                _voiceLoopState.value = VoiceLoopState.PERMISSION_REQUIRED
                _lastErrorMessage.value = "Acordă permisiunea de microfon pentru a vorbi cu ANA."
            }
            else -> {
                Timber.w("MasterVoiceManager SpeechRecognizer error=$error, retrying...")
                scheduleListeningRestart(1200L)
            }
        }
    }

    override fun onReadyForSpeech(p0: Bundle?) {
        _voiceLoopState.value = VoiceLoopState.LISTENING
    }

    override fun onBeginningOfSpeech() {}
    override fun onBufferReceived(p0: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(p0: Int, p1: Bundle?) {}

    fun stop() {
        isHandsFreeEnabled.set(false)
        cancelPendingRestart()
        activeDialogueJob?.cancel()
        isThinking.set(false)
        isListening.set(false)
        mainHandler.post { destroyRecognizerOnMain() }
        _voiceLoopState.value = VoiceLoopState.IDLE
    }
}
