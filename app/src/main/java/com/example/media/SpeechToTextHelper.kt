package com.example.media

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.R

enum class SpeechRecognitionLanguage(
    val localeTag: String,
    val shortLabel: String
) {
    ARABIC("ar-SA", "عربي"),
    ENGLISH("en-US", "EN")
}

data class SpeechRecognitionState(
    val isListening: Boolean = false,
    val isFinalizing: Boolean = false,
    val partialText: String = "",
    val rmsDb: Float = 0f,
    val language: SpeechRecognitionLanguage = SpeechRecognitionLanguage.ARABIC
)

class SpeechToTextHelper(
    context: Context,
    private val onTranscriptReady: (String) -> Unit,
    private val onError: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private var speechRecognizer: SpeechRecognizer? = null
    private var currentState = SpeechRecognitionState()

    private val _state = kotlinx.coroutines.flow.MutableStateFlow(currentState)
    val state: kotlinx.coroutines.flow.StateFlow<SpeechRecognitionState> = _state

    fun isRecognitionAvailable(): Boolean =
        runCatching { SpeechRecognizer.isRecognitionAvailable(appContext) }.getOrDefault(false)

    fun buildFallbackRecognizerIntent(): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentState.language.localeTag)
            putExtra(RecognizerIntent.EXTRA_PROMPT, appContext.getString(R.string.speech_listening_status))
        }

    fun setLanguage(language: SpeechRecognitionLanguage) {
        updateState { it.copy(language = language) }
        if (currentState.isListening) {
            cancel()
            startListening()
        }
    }

    fun startListening(): Boolean {
        if (currentState.isListening) return true
        if (!isRecognitionAvailable()) {
            return false
        }

        return runCatching {
            val recognizer = speechRecognizer ?: SpeechRecognizer.createSpeechRecognizer(appContext).also {
                it.setRecognitionListener(recognitionListener)
                speechRecognizer = it
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentState.language.localeTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, currentState.language.localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            }

            updateState {
                it.copy(
                    isListening = true,
                    isFinalizing = false,
                    partialText = "",
                    rmsDb = 0f
                )
            }
            recognizer.startListening(intent)
            true
        }.getOrElse { err ->
            updateState {
                it.copy(isListening = false, isFinalizing = false, partialText = "", rmsDb = 0f)
            }
            onError(err.localizedMessage ?: appContext.getString(R.string.speech_unavailable_error))
            false
        }
    }

    fun stopListening() {
        if (!currentState.isListening) return
        updateState { it.copy(isFinalizing = true) }
        runCatching { speechRecognizer?.stopListening() }
            .onFailure { cancel() }
    }

    fun cancel() {
        runCatching { speechRecognizer?.cancel() }
        updateState {
            it.copy(isListening = false, isFinalizing = false, partialText = "", rmsDb = 0f)
        }
    }

    fun release() {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
        updateState {
            it.copy(isListening = false, isFinalizing = false, partialText = "", rmsDb = 0f)
        }
    }

    private inline fun updateState(transform: (SpeechRecognitionState) -> SpeechRecognitionState) {
        currentState = transform(currentState)
        _state.value = currentState
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            updateState { it.copy(isListening = true, isFinalizing = false) }
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            updateState { it.copy(rmsDb = normalized) }
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            updateState { it.copy(isFinalizing = true, rmsDb = 0f) }
        }

        override fun onError(error: Int) {
            val bufferedPartial = currentState.partialText.trim()
            updateState {
                it.copy(isListening = false, isFinalizing = false, partialText = "", rmsDb = 0f)
            }
            if ((error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) &&
                bufferedPartial.isNotEmpty()
            ) {
                onTranscriptReady(bufferedPartial)
                return
            }
            val message = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH -> appContext.getString(R.string.speech_no_match_error)
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> appContext.getString(R.string.speech_timeout_error)
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> appContext.getString(R.string.mic_permission_denied)
                SpeechRecognizer.ERROR_AUDIO -> "تعذر التقاط الصوت من الميكروفون"
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "تعذر الاتصال بخدمة التعرف على الكلام، تحقق من الإنترنت"
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "محرك التعرف على الكلام مشغول حالياً، أعد المحاولة"
                else -> appContext.getString(R.string.speech_no_match_error)
            }
            onError(message)
        }

        override fun onResults(results: Bundle?) {
            val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val transcript = candidates.firstOrNull { it.isNotBlank() }?.trim()
                ?: currentState.partialText.trim()
            updateState {
                it.copy(isListening = false, isFinalizing = false, partialText = "", rmsDb = 0f)
            }
            if (transcript.isNotBlank()) {
                onTranscriptReady(transcript)
            } else {
                onError(appContext.getString(R.string.speech_no_match_error))
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull { it.isNotBlank() }
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty()) {
                updateState { it.copy(partialText = partial) }
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
