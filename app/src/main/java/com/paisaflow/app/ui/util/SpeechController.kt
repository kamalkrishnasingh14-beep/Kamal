package com.paisaflow.app.ui.util

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * Offline Android Text-to-Speech controller powering Touch-to-Speak mode
 * and Listen buttons on AI Assistant responses.
 */
class SpeechController(
    context: Context,
    private val onUnavailable: ((String) -> Unit)? = null
) {

    private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    @Volatile private var initFailed = false
    @Volatile private var pendingText: String? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    runCatching {
                        val indian = Locale.forLanguageTag("en-IN")
                        val res = tts?.setLanguage(indian)
                        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                            tts?.setLanguage(Locale.getDefault())
                        }
                        tts?.setSpeechRate(0.98f)
                        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                _isSpeaking.value = true
                            }

                            override fun onDone(utteranceId: String?) {
                                _isSpeaking.value = false
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                _isSpeaking.value = false
                            }
                        })
                        ready = true
                        pendingText?.let { queued ->
                            pendingText = null
                            speak(queued)
                        }
                    }.onFailure {
                        initFailed = true
                    }
                } else {
                    initFailed = true
                }
            }
        }.onFailure {
            initFailed = true
        }
    }

    fun speak(text: String) {
        if (text.isBlank()) return
        if (initFailed) {
            onUnavailable?.invoke("Text-to-Speech engine is unavailable on this device.")
            return
        }
        if (!ready) {
            pendingText = text
            return
        }
        val spoken = text
            .replace("₹", "rupees ")
            .replace("•", " ")
            .replace("·", ", ")
            .replace("\n", ". ")
        runCatching {
            val result = tts?.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
            if (result == TextToSpeech.ERROR) {
                onUnavailable?.invoke("Could not speak reply. Check your phone's Text-to-Speech settings.")
            }
        }.onFailure {
            onUnavailable?.invoke("Could not speak reply on this device.")
        }
    }

    fun stop() {
        pendingText = null
        runCatching { tts?.stop() }
        _isSpeaking.value = false
    }

    fun release() {
        pendingText = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ready = false
        _isSpeaking.value = false
    }
}
