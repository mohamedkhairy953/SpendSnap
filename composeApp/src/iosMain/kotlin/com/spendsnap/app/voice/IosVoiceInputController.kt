package com.spendsnap.app.voice

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionDuckOthers
import platform.AVFAudio.AVAudioSessionCategoryRecord
import platform.AVFAudio.AVAudioSessionModeMeasurement
import platform.AVFAudio.setActive
import platform.Foundation.NSLocale
import platform.Speech.SFSpeechAudioBufferRecognitionRequest
import platform.Speech.SFSpeechRecognitionTask
import platform.Speech.SFSpeechRecognizer
import platform.Speech.SFSpeechRecognizerAuthorizationStatus
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

@OptIn(ExperimentalForeignApi::class)
class IosVoiceInputController : VoiceInputController {

    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    override val state: StateFlow<VoiceState> = _state.asStateFlow()

    override val isAvailable: Boolean
        get() = SFSpeechRecognizer()?.isAvailable() == true

    private var audioEngine: AVAudioEngine? = null
    private var recognitionRequest: SFSpeechAudioBufferRecognitionRequest? = null
    private var recognitionTask: SFSpeechRecognitionTask? = null
    private var latestPartialText: String = ""

    override fun startListening(localeTag: String) {
        SFSpeechRecognizer.requestAuthorization { authStatus ->
            dispatch_async(dispatch_get_main_queue()) {
                if (authStatus != SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized) {
                    _state.value = VoiceState.Error("Speech recognition permission is required in iOS Settings.")
                    return@dispatch_async
                }

                AVAudioSession.sharedInstance().requestRecordPermission { micGranted ->
                    dispatch_async(dispatch_get_main_queue()) {
                        if (!micGranted) {
                            _state.value = VoiceState.Error("Microphone permission is required for voice entry.")
                        } else {
                            beginRecognition(localeTag)
                        }
                    }
                }
            }
        }
    }

    private fun beginRecognition(localeTag: String) {
        cleanupSession()
        latestPartialText = ""

        val recognizer = SFSpeechRecognizer(locale = NSLocale(localeIdentifier = localeTag))
        if (!recognizer.isAvailable()) {
            _state.value = VoiceState.Error("Speech recognition is currently unavailable.")
            return
        }

        val audioSession = AVAudioSession.sharedInstance()
        val sessionConfigured = audioSession.setCategory(
            category = AVAudioSessionCategoryRecord,
            mode = AVAudioSessionModeMeasurement,
            options = AVAudioSessionCategoryOptionDuckOthers,
            error = null
        ) && audioSession.setActive(true, error = null)

        if (!sessionConfigured) {
            _state.value = VoiceState.Error("Could not activate iOS audio session.")
            return
        }

        val request = SFSpeechAudioBufferRecognitionRequest().apply {
            shouldReportPartialResults = true
        }
        val engine = AVAudioEngine()
        val inputNode = engine.inputNode
        val recordingFormat = inputNode.outputFormatForBus(0u)

        inputNode.installTapOnBus(
            bus = 0u,
            bufferSize = 1024u,
            format = recordingFormat
        ) { buffer, _ ->
            if (buffer != null) {
                request.appendAudioPCMBuffer(buffer)
            }
        }

        engine.prepare()
        val started = engine.startAndReturnError(null)
        if (!started) {
            cleanupSession()
            _state.value = VoiceState.Error("Could not start microphone capture.")
            return
        }

        audioEngine = engine
        recognitionRequest = request
        _state.value = VoiceState.Listening("")

        recognitionTask = recognizer.recognitionTaskWithRequest(request) { result, error ->
            dispatch_async(dispatch_get_main_queue()) {
                val transcript = result?.bestTranscription?.formattedString?.trim().orEmpty()
                if (transcript.isNotEmpty()) {
                    latestPartialText = transcript
                    if (result?.isFinal() == true) {
                        cleanupSession()
                        _state.value = VoiceState.Result(transcript)
                        return@dispatch_async
                    } else {
                        _state.value = VoiceState.Listening(transcript)
                    }
                }

                if (error != null) {
                    val fallback = latestPartialText.trim()
                    cleanupSession()
                    if (fallback.isNotEmpty()) {
                        _state.value = VoiceState.Result(fallback)
                    } else {
                        _state.value = VoiceState.Error(error.localizedDescription)
                    }
                }
            }
        }
    }

    override fun stopListening() {
        dispatch_async(dispatch_get_main_queue()) {
            val captured = latestPartialText.trim()
            cleanupSession()
            if (captured.isNotEmpty()) {
                _state.value = VoiceState.Result(captured)
            } else {
                _state.value = VoiceState.Idle
            }
        }
    }

    override fun clearState() {
        latestPartialText = ""
        _state.value = VoiceState.Idle
    }

    private fun cleanupSession() {
        audioEngine?.let { engine ->
            if (engine.isRunning()) {
                engine.stop()
            }
            engine.inputNode.removeTapOnBus(0u)
        }
        recognitionRequest?.endAudio()
        recognitionTask?.cancel()
        audioEngine = null
        recognitionRequest = null
        recognitionTask = null
    }
}
