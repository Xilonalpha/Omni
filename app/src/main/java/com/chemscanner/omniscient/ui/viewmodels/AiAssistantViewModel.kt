package com.chemscanner.omniscient.ui.viewmodels

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chemscanner.omniscient.marrow.data.dao.ChatMessageDao
import com.chemscanner.omniscient.marrow.data.models.ChatMessage
import com.chemscanner.omniscient.marrow.ml.LocalVisionEngine
import com.chemscanner.omniscient.marrow.repository.GlobalKnowledgeRepository
import com.chemscanner.omniscient.marrow.repository.UserRepository
import com.chemscanner.omniscient.marrow.repository.UserSettingsRepository
import com.chemscanner.omniscient.marrow.services.FreeAiEngine
import com.chemscanner.omniscient.marrow.services.GeminiLiveService
import com.chemscanner.omniscient.marrow.services.GeminiService
import com.chemscanner.omniscient.marrow.services.LocalGgufEngineService
import com.chemscanner.omniscient.marrow.services.LocalNeuralEngine
import com.chemscanner.omniscient.marrow.services.OmniAiService
import com.chemscanner.omniscient.marrow.services.TextToSpeechService
import com.chemscanner.omniscient.marrow.services.VoiceLoopState
import com.chemscanner.omniscient.marrow.utils.NetworkHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

enum class AiModel(val displayName: String) {
    AUTO("AUTO GRATUIT (Hibrid Fără Cheie)"),
    POLLINATIONS_FREE("Pollinations AI (Gratuit)"),
    MISTRAL_FREE("Mistral Open (Gratuit)"),
    LLAMA_FREE("Llama Open (Gratuit)"),
    DEEPSEEK_FREE("DeepSeek Open (Gratuit)"),
    FREE_WEB_SCIENCE("PubChem + Wikipedia (Gratuit)"),
    GEMMA_LOCAL("Motor Local Offline (0 Internet)")
}

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val scannedMoleculeName: String? = null,
    val isAnaIstlaRemembering: Boolean = false,
    val visionDiscovery: String? = null,
    val isAssemblingFile: Boolean = false,
    val isThinking: Boolean = false,
    val selectedFileUri: Uri? = null,
    val selectedFileName: String? = null,
    val isLiveS2SActive: Boolean = false,
    val voiceLoopState: VoiceLoopState = VoiceLoopState.IDLE,
    val livePartialTranscript: String = "",
    val voiceErrorMessage: String? = null,
    val isOfflineModeActive: Boolean = false,
    val selectedModel: AiModel = AiModel.AUTO
)

/**
 * THE AI ASSISTANT VIEWMODEL v118 (HANDS-FREE CHATGPT VOICE + MULTI-TURN MEMORY).
 */
@HiltViewModel
class AiAssistantViewModel @Inject constructor(
    private val application: Application,
    private val geminiService: GeminiService,
    private val geminiLiveService: GeminiLiveService,
    private val localAi: LocalNeuralEngine,
    private val visionEngine: LocalVisionEngine,
    private val chatMessageDao: ChatMessageDao,
    private val userRepository: UserRepository,
    private val userSettingsRepository: UserSettingsRepository,
    private val textToSpeechService: TextToSpeechService,
    private val globalKnowledge: GlobalKnowledgeRepository,
    private val networkHelper: NetworkHelper,
    private val omniAiService: OmniAiService,
    private val localGgufEngine: LocalGgufEngineService
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private val sessionId: String = "XILON_ANA_PERMANENT_LINK"

    init {
        checkSecurityContext()
        recallMemories()
        observeLiveVoiceStreams()
        monitorConnectivity()
    }

    private fun checkSecurityContext() {
        val userAuth = userRepository.hashCode()
        val settings = userSettingsRepository.hashCode()
        Timber.d("Marrow Core: Security Context Initialized [$userAuth:$settings]")
    }

    private fun monitorConnectivity() {
        viewModelScope.launch {
            while (true) {
                val isConnected = networkHelper.isNetworkConnected()
                if (_uiState.value.isOfflineModeActive == isConnected) {
                    _uiState.update { it.copy(isOfflineModeActive = !isConnected) }
                }
                kotlinx.coroutines.delay(5000)
            }
        }
    }

    fun selectModel(model: AiModel) {
        _uiState.update { it.copy(selectedModel = model) }
        val msg = when (model) {
            AiModel.AUTO -> "Motorul hibrid 100% gratuit activat."
            AiModel.GEMMA_LOCAL -> "Motorul local offline activat."
            else -> "Am selectat ${model.displayName}."
        }
        textToSpeechService.speak(msg, "ro", true)
    }

    private fun observeLiveVoiceStreams() {
        viewModelScope.launch {
            geminiLiveService.isLiveActive.collect { active ->
                _uiState.update { it.copy(isLiveS2SActive = active) }
            }
        }
        viewModelScope.launch {
            geminiLiveService.voiceLoopState.collect { loopState ->
                _uiState.update {
                    it.copy(
                        voiceLoopState = loopState,
                        isThinking = it.isThinking || (it.isLiveS2SActive && loopState == VoiceLoopState.THINKING)
                    )
                }
            }
        }
        viewModelScope.launch {
            geminiLiveService.livePartialText.collect { partial ->
                _uiState.update { it.copy(livePartialTranscript = partial) }
            }
        }
        viewModelScope.launch {
            geminiLiveService.lastErrorMessage.collect { err ->
                _uiState.update { it.copy(voiceErrorMessage = err) }
            }
        }
        viewModelScope.launch {
            geminiLiveService.voiceTurnEvents.collect { event ->
                val userMsg = ChatMessage(sessionId = sessionId, content = event.userText, role = "user")
                val aiMsg = ChatMessage(sessionId = sessionId, content = event.aiReply, role = "AI")
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages + userMsg + aiMsg,
                        isThinking = false,
                        livePartialTranscript = ""
                    )
                }
                saveMessage(userMsg)
                saveMessage(aiMsg)
            }
        }
    }

    fun toggleLiveS2S() {
        if (_uiState.value.isLiveS2SActive) {
            geminiLiveService.stopLiveLink()
        } else {
            textToSpeechService.stop()
            val recentHistory = buildConversationHistory(_uiState.value.messages)
            geminiLiveService.startSovereignLiveLink(historySeed = recentHistory)
        }
    }

    fun startLiveS2SAfterPermission() {
        if (!_uiState.value.isLiveS2SActive) {
            textToSpeechService.stop()
            val recentHistory = buildConversationHistory(_uiState.value.messages)
            geminiLiveService.startSovereignLiveLink(historySeed = recentHistory)
        }
    }

    private fun recallMemories() {
        viewModelScope.launch {
            _uiState.update { it.copy(isAnaIstlaRemembering = true) }
            val pastMessages = chatMessageDao.getChatMessages(sessionId).first()
            if (pastMessages.isNotEmpty()) {
                _uiState.update { it.copy(messages = pastMessages, isAnaIstlaRemembering = false) }
            } else {
                generateProactiveWelcome()
            }
        }
    }

    private suspend fun generateProactiveWelcome() {
        val welcomeText =
            "Salut, Xilon! Sunt ANA, asistentul creat de tine în OmniSovereign Lab. " +
                "Putem vorbi liber despre absolut orice îți dorești — apasă pe microfon pentru conversație vocală continuă fără să atingi telefonul sau scrie-mi direct aici!"
        val welcome = ChatMessage(sessionId = sessionId, content = welcomeText, role = "AI")
        _uiState.update { it.copy(messages = listOf(welcome), isAnaIstlaRemembering = false) }
        saveMessage(welcome)
        textToSpeechService.speak(welcome.content)
    }

    fun analyzeVisualEnvironment(bitmap: Bitmap) {
        val userMsg = ChatMessage(sessionId = sessionId, content = "[Fotografie atașată pentru analiză vizuală]", role = "user")
        _uiState.update { state ->
            state.copy(
                messages = state.messages + userMsg,
                isThinking = true
            )
        }
        viewModelScope.launch {
            saveMessage(userMsg)
            try {
                val prompt = "Analizează în detaliu și obiectiv această fotografie în limba română (obiecte, text, substanțe sau detalii vizibile). Nu inventa lucruri care nu apar în imagine."
                val analysis = geminiService.analyzeImageWithPersona(bitmap, prompt, "ANA - VISION")
                finalizeAiResponse(analysis)
            } catch (e: Exception) {
                Timber.e(e, "Visual analysis failed")
                finalizeAiResponse("Nu am putut analiza imaginea: ${e.localizedMessage ?: "verifică conexiunea la internet"}.")
            } finally {
                _uiState.update { it.copy(visionDiscovery = null, isThinking = false) }
            }
        }
    }

    private fun buildConversationHistory(messages: List<ChatMessage>): List<Pair<String, String>> {
        return messages.takeLast(10).map { msg ->
            val role = if (msg.role.equals("user", ignoreCase = true)) "user" else "assistant"
            role to msg.content
        }
    }

    fun sendMessage(userMessage: String) {
        val trimmed = userMessage.trim()
        val currentFileUri = _uiState.value.selectedFileUri
        val currentFileName = _uiState.value.selectedFileName

        if (currentFileUri != null) {
            processFileWithPrompt(currentFileUri, currentFileName ?: "file", trimmed)
            _uiState.update { it.copy(selectedFileUri = null, selectedFileName = null) }
            return
        }
        if (trimmed.isBlank()) return

        val userMsg = ChatMessage(sessionId = sessionId, content = trimmed, role = "user")
        val updatedMessages = _uiState.value.messages + userMsg
        _uiState.update { it.copy(messages = updatedMessages, isThinking = true) }

        viewModelScope.launch {
            saveMessage(userMsg)

            val history = buildConversationHistory(updatedMessages)
            val isConnected = networkHelper.isNetworkConnected()

            try {
                val response = when {
                    // Cazul 0: Modelul Local GGUF este activat -> PREIA TOATE COMENZILE!
                    localGgufEngine.isTakeoverActive() -> {
                        geminiService.generateConversation(history)
                    }

                    // Cazul 1: Forțat pe local sau FĂRĂ INTERNET
                    !isConnected || _uiState.value.selectedModel == AiModel.GEMMA_LOCAL -> {
                        val localRes = localAi.generateResponse(trimmed)
                        if (!isConnected) "🌐 OFFLINE: $localRes" else localRes
                    }

                    // Cazul 2: Avem internet -> Motor 100% gratuit cu memorie multi-turn
                    else -> {
                        when (_uiState.value.selectedModel) {
                            AiModel.AUTO -> geminiService.generateConversation(history, "ANA", FreeAiEngine.MODEL_FREE_AUTO)
                            AiModel.POLLINATIONS_FREE -> geminiService.generateConversation(history, "ANA", FreeAiEngine.MODEL_FREE_AUTO)
                            AiModel.MISTRAL_FREE -> geminiService.generateConversation(history, "ANA", FreeAiEngine.MODEL_FREE_MISTRAL)
                            AiModel.LLAMA_FREE -> geminiService.generateConversation(history, "ANA", FreeAiEngine.MODEL_FREE_LLAMA)
                            AiModel.DEEPSEEK_FREE -> geminiService.generateConversation(history, "ANA", FreeAiEngine.MODEL_FREE_DEEPSEEK)
                            AiModel.FREE_WEB_SCIENCE -> omniAiService.generateSupremeInsight(
                                trimmed,
                                OmniAiService.AiModel.TAVILY_SEARCH
                            )
                            AiModel.GEMMA_LOCAL -> localAi.generateResponse(trimmed)
                        }
                    }
                }

                finalizeAiResponse(response)
            } catch (e: Exception) {
                Timber.e(e, "Neural link failure")
                finalizeAiResponse("Interferență detectată: ${e.message}. Verifică conexiunea la internet.")
            } finally {
                _uiState.update { it.copy(visionDiscovery = null, isThinking = false) }
            }
        }
    }

    private suspend fun finalizeAiResponse(text: String) {
        val aiMsg = ChatMessage(sessionId = sessionId, content = text, role = "AI")
        _uiState.update { state ->
            state.copy(messages = state.messages + aiMsg)
        }
        saveMessage(aiMsg)
        textToSpeechService.speak(text)
    }

    private suspend fun saveMessage(message: ChatMessage) = chatMessageDao.insert(message)

    fun onFileSelected(uri: Uri, name: String) {
        _uiState.update { it.copy(selectedFileUri = if (uri == Uri.EMPTY) null else uri, selectedFileName = name) }
    }

    private fun processFileWithPrompt(uri: Uri, fileName: String, prompt: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isThinking = true) }
            try {
                val response = geminiService.analyzeFile(uri, "application/octet-stream", prompt, "ANA")
                finalizeAiResponse(response)
            } catch (e: Exception) {
                finalizeAiResponse("Eroare fișier: ${e.message}")
            } finally {
                _uiState.update { it.copy(isThinking = false) }
            }
        }
    }

    // --- LABORATORY FUNCTIONS ---
    fun analyzeIngredients(ingredients: String) = sendMessage("Analizează ingredientele: $ingredients")
    fun solveChemistryProblem(problem: String) = sendMessage("Rezolvă problema de chimie: $problem")
    fun generateSustainabilityReport(moleculeName: String) = sendMessage("Sustenabilitate $moleculeName")
    fun analyzePatents(moleculeName: String) = sendMessage("Patente $moleculeName")
    fun predictProperties(moleculeName: String) = sendMessage("Proprietăți $moleculeName")
    fun getHealthAndSafetyInfo(moleculeName: String) = sendMessage("Siguranță $moleculeName")
    fun generateChemicalNetworkReport(moleculeName: String) = sendMessage("Rețea $moleculeName")
    fun getDesignSuggestions(description: String) = sendMessage("Sugestii design molecular pentru: $description")

    fun clearChat() {
        viewModelScope.launch {
            chatMessageDao.deleteHistory(sessionId)
            _uiState.update { it.copy(messages = emptyList()) }
            recallMemories()
        }
    }

    fun speakMessage(message: ChatMessage) = textToSpeechService.speak(message.content)

    fun suggestQuestions(): List<String> = listOf(
        "Cine ești și cine te-a creat?",
        "Hai să vorbim liber despre orice",
        "Ce noutăți științifice avem în 2026?"
    )
}
