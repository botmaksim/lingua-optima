/**
 * @file AndroidSpeechManager.kt
 * @brief Native Android SpeechRecognizer wrapper feeding spoken transcripts into PhoneticAlignmentEngine.
 */
package com.linguaoptima.mobile

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * @brief Manages Android microphone speech-to-text capture with duration measurement for pronunciation scoring.
 */
class AndroidSpeechManager(
    private val context: Context,
    private val onTranscriptReady: (transcript: String, durationSeconds: Int) -> Unit,
    private val onErrorMessage: (String) -> Unit
) {
    private var recognizer: SpeechRecognizer? = null
    private var startMillis: Long = 0L

    /**
     * @brief Starts Android OS voice recognition session in US English.
     */
    fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onErrorMessage("On-device SpeechRecognizer unavailable; type transcript manually below.")
            return
        }
        stopListening()
        startMillis = System.currentTimeMillis()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}

                override fun onError(error: Int) {
                    onErrorMessage("Speech recognition error code: $error")
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spoken = matches?.firstOrNull().orEmpty()
                    val elapsedSec = maxOf(1, ((System.currentTimeMillis() - startMillis) / 1000L).toInt())
                    onTranscriptReady(spoken, elapsedSec)
                }
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            }
            startListening(intent)
        }
    }

    /**
     * @brief Releases native SpeechRecognizer resources safely.
     */
    fun stopListening() {
        recognizer?.destroy()
        recognizer = null
    }
}
