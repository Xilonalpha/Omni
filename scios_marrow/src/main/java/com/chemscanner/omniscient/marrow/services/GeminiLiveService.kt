package com.chemscanner.omniscient.marrow.services

import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * FREE LIVE S2S HANDS-FREE CONVERSATION SERVICE v3.0 (ZERO-COST, ZERO-TOUCH).
 *
 * Replaces the previous dead AudioRecord stub that locked the microphone hardware.
 * Now orchestrates a real continuous Speech-to-Speech conversation loop with ANA
 * via MasterVoiceManager (SpeechRecognizer -> FreeAiEngine/Local GGUF -> TextToSpeech -> Auto-Listen).
 */
@Singleton
class GeminiLiveService @Inject constructor(
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val masterVoice: MasterVoiceManager,
    private val keyVault: SovereignKeyVault,
    private val ttsService: TextToSpeechService
) {
    private val _isLiveActive = MutableStateFlow(false)
    val isLiveActive: StateFlow<Boolean> = _isLiveActive.asStateFlow()

    val voiceLoopState: StateFlow<VoiceLoopState> = masterVoice.voiceLoopState
    val livePartialText: StateFlow<String> = masterVoice.livePartialText
    val lastErrorMessage: StateFlow<String?> = masterVoice.lastErrorMessage
    val voiceTurnEvents: SharedFlow<VoiceTurnEvent> = masterVoice.voiceTurnEvents

    fun startSovereignLiveLink(historySeed: List<Pair<String, String>> = emptyList()) {
        if (_isLiveActive.value) return
        _isLiveActive.value = true
        if (historySeed.isNotEmpty()) {
            masterVoice.seedConversationHistory(historySeed)
        }
        Timber.d("GeminiLiveService: Starting hands-free Speech-to-Speech conversation with ANA")
        globalKnowledge.logEvent("VOICE_S2S", "Conversație vocală live ANA activată (hands-free).", 3)
        masterVoice.enableHandsFreeAndListen()
    }

    fun stopLiveLink() {
        if (!_isLiveActive.value) return
        _isLiveActive.value = false
        Timber.d("GeminiLiveService: Stopping live Speech-to-Speech conversation")
        ttsService.stop()
        masterVoice.pauseHandsFree()
        globalKnowledge.logEvent("VOICE_S2S", "Conversație vocală live ANA oprită.", 2)
    }
}
