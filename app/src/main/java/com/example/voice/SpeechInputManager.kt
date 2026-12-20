package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.data.VoiceLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "SpeechInputManager"

class SpeechInputManager(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private var onPartialCallback: ((String) -> Unit)? = null
    private var onFinalCallback: ((String) -> Unit)? = null
    private var onNoMatchCallback: (() -> Unit)? = null
    private var onErrorCallback: ((String) -> Unit)? = null

    fun isAvailable(): Boolean = try {
        SpeechRecognizer.isRecognitionAvailable(appContext)
    } catch (_: Exception) {
        false
    }

    fun startListening(
        language: VoiceLanguage,
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onNoMatch: () -> Unit,
        onError: (String) -> Unit
    ) {
        onPartialCallback = onPartial
        onFinalCallback = onFinal
        onNoMatchCallback = onNoMatch
        onErrorCallback = onError

        mainHandler.post {
            if (!isAvailable()) {
                _isListening.value = false
                onError("Speech recognition service is unavailable on this device.")
                return@post
            }

            try {
                destroyInternal()
                val speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
                recognizer = speechRecognizer

                speechRecognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                    }

                    override fun onBeginningOfSpeech() {
                        _isListening.value = true
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        // Typical rmsdB ranges from -2 to 10+
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _micLevel.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _isListening.value = false
                        _micLevel.value = 0f
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        _micLevel.value = 0f
                        when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                                onNoMatchCallback?.invoke()
                            }

                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                                Log.w(TAG, "Recognizer busy; signalling retry")
                                onNoMatchCallback?.invoke()
                            }

                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                onErrorCallback?.invoke("Microphone permission is required to listen.")
                            }

                            SpeechRecognizer.ERROR_AUDIO -> {
                                onErrorCallback?.invoke("Could not capture microphone audio.")
                            }

                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                                onErrorCallback?.invoke("Speech recognition needs a stable network connection.")
                            }

                            else -> {
                                Log.w(TAG, "SpeechRecognizer error=$error")
                                onNoMatchCallback?.invoke()
                            }
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        _micLevel.value = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull().orEmpty().trim()
                        if (text.isNotEmpty()) {
                            onFinalCallback?.invoke(text)
                        } else {
                            onNoMatchCallback?.invoke()
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val partial = matches?.firstOrNull().orEmpty().trim()
                        if (partial.isNotEmpty()) {
                            onPartialCallback?.invoke(partial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                val localeTag = when (language) {
                    VoiceLanguage.AUTO -> Locale.getDefault().toLanguageTag().ifBlank { "en-US" }
                    VoiceLanguage.ENGLISH -> "en-US"
                    VoiceLanguage.HINDI -> "hi-IN"
                    VoiceLanguage.NEPALI -> "ne-NP"
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                    putExtra(
                        RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                        1200L
                    )
                }

                speechRecognizer.startListening(intent)
                _isListening.value = true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start SpeechRecognizer", e)
                _isListening.value = false
                _micLevel.value = 0f
                onError("Unable to start voice recognition right now.")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                recognizer?.stopListening()
            } catch (_: Exception) {
            }
            _isListening.value = false
            _micLevel.value = 0f
        }
    }

    fun cancel() {
        mainHandler.post {
            try {
                recognizer?.cancel()
            } catch (_: Exception) {
            }
            _isListening.value = false
            _micLevel.value = 0f
        }
    }

    fun release() {
        mainHandler.post {
            destroyInternal()
            _isListening.value = false
            _micLevel.value = 0f
        }
    }

    private fun destroyInternal() {
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
    }
}
