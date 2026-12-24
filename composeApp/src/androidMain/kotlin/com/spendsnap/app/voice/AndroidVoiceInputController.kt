package com.spendsnap.app.voice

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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AndroidVoiceInputController(
    private val context: Context,
    private val requestAudioPermission: (onResult: (Boolean) -> Unit) -> Unit
) : VoiceInputController {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    override val state: StateFlow<VoiceState> = _state.asStateFlow()

    override val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    private var speechRecognizer: SpeechRecognizer? = null
    private var latestPartialText: String = ""

    override fun startListening(localeTag: String) {
        if (!isAvailable) {
            _state.value = VoiceState.Error("Speech recognition is not available on this device.")
            return
        }

        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            requestAudioPermission { granted ->
                if (granted) {
                    beginRecognitionOnMainThread(localeTag)
                } else {
                    _state.value = VoiceState.Error("Microphone permission is needed for voice entry.")
                }
            }
            return
        }

        beginRecognitionOnMainThread(localeTag)
    }

    private fun beginRecognitionOnMainThread(localeTag: String) {
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
                latestPartialText = ""

                val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _state.value = VoiceState.Listening("")
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}

                    override fun onError(error: Int) {
                        val fallback = latestPartialText.trim()
                        if (fallback.isNotEmpty() &&
                            (error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || error == SpeechRecognizer.ERROR_NO_MATCH)
                        ) {
                            _state.value = VoiceState.Result(fallback)
                        } else {
                            _state.value = VoiceState.Error(errorMessageFor(error))
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val best = matches?.firstOrNull()?.trim().orEmpty()
                        if (best.isNotEmpty()) {
                            _state.value = VoiceState.Result(best)
                        } else if (latestPartialText.isNotBlank()) {
                            _state.value = VoiceState.Result(latestPartialText.trim())
                        } else {
                            _state.value = VoiceState.Error("Didn't catch that. Try again.")
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val partial = matches?.firstOrNull()?.trim().orEmpty()
                        if (partial.isNotEmpty()) {
                            latestPartialText = partial
                            _state.value = VoiceState.Listening(partial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }

                speechRecognizer = recognizer
                _state.value = VoiceState.Listening("")
                recognizer.startListening(intent)
            } catch (e: Exception) {
                _state.value = VoiceState.Error("Could not start voice input: ${e.message ?: "unknown error"}")
            }
        }
    }

    override fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
                val partial = latestPartialText.trim()
                if (partial.isNotEmpty()) {
                    _state.value = VoiceState.Result(partial)
                } else {
                    _state.value = VoiceState.Idle
                }
            } catch (_: Exception) {
                _state.value = VoiceState.Idle
            }
        }
    }

    override fun clearState() {
        latestPartialText = ""
        _state.value = VoiceState.Idle
    }

    fun release() {
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
            } catch (_: Exception) {
            } finally {
                speechRecognizer = null
            }
        }
    }

    private fun errorMessageFor(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition."
        SpeechRecognizer.ERROR_NO_MATCH -> "Couldn't understand speech. Try speaking clearly."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice recognizer is busy. Try again."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
        else -> "Voice input failed (code $code)."
    }
}
