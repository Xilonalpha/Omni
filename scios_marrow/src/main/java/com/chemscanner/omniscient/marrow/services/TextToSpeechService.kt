package com.chemscanner.omniscient.marrow.services

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * TEXT TO SPEECH SERVICE v4.0 (HANDS-FREE RESILIENT).
 *
 * Improvements:
 * - Implements modern onError(id, errorCode) and onStop(id, interrupted) so isSpeaking NEVER gets stuck true.
 * - Buffers speech requests made before onInit completes (fixes silent welcome greeting).
 * - Cleans Markdown, URLs, JSON blocks, and splits long replies cleanly so voice never truncates or errors out.
 */
@Singleton
class TextToSpeechService @Inject constructor(
    @ApplicationContext private val context: Context
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var pendingUtterance: Pair<String, String>? = null
    private var activeFinalUtteranceId: String? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        initEngine()
    }

    private fun initEngine() {
        try {
            tts = TextToSpeech(context, this)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    if (utteranceId == null || utteranceId == activeFinalUtteranceId) {
                        _isSpeaking.value = false
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    Timber.w("TTS onError code=$errorCode for $utteranceId")
                    _isSpeaking.value = false
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    _isSpeaking.value = false
                }
            })
        } catch (e: Exception) {
            Timber.e(e, "Failed to construct TextToSpeech engine")
            _isSpeaking.value = false
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isInitialized = true
            try {
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
            } catch (_: Exception) {
            }
            setLanguage("ro")
            pendingUtterance?.let { (text, lang) ->
                pendingUtterance = null
                speak(text, lang, useQueue = false)
            }
        } else {
            Timber.e("Marrow: TTS Init failed with status=$status")
            _isSpeaking.value = false
        }
    }

    fun setLanguage(langCode: String) {
        val locale = when (langCode.lowercase(Locale.ROOT)) {
            "ro" -> Locale("ro", "RO")
            "it" -> Locale.ITALIAN
            "fr" -> Locale.FRENCH
            "en" -> Locale.ENGLISH
            else -> Locale("ro", "RO")
        }

        tts?.let { engine ->
            val result = engine.setLanguage(locale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
                Timber.w("TTS: $langCode not supported, falling back to US English.")
            }
            engine.setPitch(1.02f)
            engine.setSpeechRate(1.02f)
        }
    }

    /**
     * Curăță textul de simboluri Markdown, URL-uri brute și caractere nepronunțabile înainte de vorbire.
     */
    private fun cleanTextForSpeech(text: String): String {
        return text
            .replace(Regex("```[\\s\\S]*?```"), " cod ")
            .replace(Regex("https?://\\S+"), "")
            .replace(Regex("[*_#`~>|\\[\\]]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun chunkText(cleanText: String, maxChunkSize: Int = 1800): List<String> {
        if (cleanText.length <= maxChunkSize) return listOf(cleanText)
        val chunks = mutableListOf<String>()
        var remaining = cleanText
        while (remaining.length > maxChunkSize) {
            val splitAt = remaining.lastIndexOf('.', maxChunkSize)
                .takeIf { it > maxChunkSize / 2 }
                ?: remaining.lastIndexOf(' ', maxChunkSize).takeIf { it > 0 }
                ?: maxChunkSize
            chunks.add(remaining.substring(0, splitAt + 1).trim())
            remaining = remaining.substring(splitAt + 1).trim()
        }
        if (remaining.isNotEmpty()) chunks.add(remaining)
        return chunks
    }

    fun speak(text: String, langCode: String = "ro", useQueue: Boolean = false) {
        if (text.isBlank()) return
        val cleanText = cleanTextForSpeech(text)
        if (cleanText.isBlank()) return

        if (!isInitialized) {
            pendingUtterance = cleanText to langCode
            return
        }

        val engine = tts ?: return
        setLanguage(langCode)

        val chunks = chunkText(cleanText)
        val baseId = "MARROW_VOICE_${System.currentTimeMillis()}"
        activeFinalUtteranceId = "${baseId}_${chunks.lastIndex}"

        _isSpeaking.value = true
        var anyQueued = false
        chunks.forEachIndexed { index, chunk ->
            val mode = if (index == 0 && !useQueue) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val utteranceId = "${baseId}_$index"
            val status = try {
                engine.speak(chunk, mode, null, utteranceId)
            } catch (e: Exception) {
                Timber.e(e, "TTS speak exception")
                TextToSpeech.ERROR
            }
            if (status == TextToSpeech.SUCCESS) {
                anyQueued = true
            }
        }

        if (!anyQueued) {
            activeFinalUtteranceId = null
            _isSpeaking.value = false
        }
    }

    fun stop() {
        pendingUtterance = null
        activeFinalUtteranceId = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _isSpeaking.value = false
    }

    fun shutdown() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        isInitialized = false
        _isSpeaking.value = false
    }
}
