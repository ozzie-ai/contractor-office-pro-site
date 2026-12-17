package com.derekflores.contractorofficepro.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.derekflores.contractorofficepro.model.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Dictation with the phone's speech service (Google or Samsung). Prefers on-device recognition; keeps listening
 * across pauses until the user taps stop, like the iPhone app. Must be used from the main thread.
 */
class VoiceRecorder(private val context: Context) {
    enum class Failure { PERMISSION, UNAVAILABLE, MICROPHONE }

    val isRecording = MutableStateFlow(false)
    /** Everything heard in this session (finished segments + the current partial). */
    val transcript = MutableStateFlow("")
    val failure = MutableStateFlow<Failure?>(null)

    private var recognizer: SpeechRecognizer? = null
    private var finished = ""
    private var language = AppLanguage.EN

    fun start(language: AppLanguage) {
        failure.value = null
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            failure.value = Failure.UNAVAILABLE
            return
        }
        this.language = language
        finished = ""
        transcript.value = ""
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply { setRecognitionListener(listener) }
        isRecording.value = true
        listen()
    }

    fun stop() {
        isRecording.value = false
        recognizer?.stopListening()
        recognizer?.destroy()
        recognizer = null
    }

    private fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (language == AppLanguage.ES) "es-US" else "en-US")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L)
        }
        recognizer?.startListening(intent)
    }

    private fun best(results: Bundle?): String =
        results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()

    private fun join(a: String, b: String) = listOf(a, b).filter { it.isNotBlank() }.joinToString(" ")

    private val listener = object : RecognitionListener {
        override fun onPartialResults(partialResults: Bundle?) {
            transcript.value = join(finished, best(partialResults))
        }

        override fun onResults(results: Bundle?) {
            finished = join(finished, best(results))
            transcript.value = finished
            if (isRecording.value) listen() // keep going across pauses
        }

        override fun onError(error: Int) {
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                    if (isRecording.value) listen()
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> { failure.value = Failure.PERMISSION; stop() }
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                    { failure.value = Failure.UNAVAILABLE; stop() }
                else -> { if (finished.isEmpty()) failure.value = Failure.MICROPHONE; stop() }
            }
        }

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
