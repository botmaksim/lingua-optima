/**
 * @file MainActivity.kt
 * @brief Android application entry point binding native photo pickers, SpeechRecognizer, SharedPreferences, and shared-client.
 */
package com.linguaoptima.mobile

import android.Manifest
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.linguaoptima.client.logic.AppSessionController
import com.linguaoptima.client.logic.OfflineDraftStore
import com.linguaoptima.client.net.LinguaOptimaApiClient
import com.linguaoptima.client.net.OkHttpTransport
import com.linguaoptima.mobile.ui.LinguaMobileViewModel
import com.linguaoptima.mobile.ui.screens.LinguaMobileApp
import java.io.File

/**
 * @brief Main Android Activity wiring Compose UI, local encrypted preferences, photo OCR picker, and voice input.
 */
class MainActivity : ComponentActivity() {
    private lateinit var viewModel: LinguaMobileViewModel
    private var speechManager: AndroidSpeechManager? = null

    private val pickImagesLauncher = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val payload = uris.mapIndexedNotNull { idx, uri ->
                contentResolver.openInputStream(uri)?.use { stream ->
                    "page-${idx + 1}.jpg" to stream.readBytes()
                }
            }
            viewModel.submitHomeworkImages(payload)
        }
    }

    private val audioPermLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            speechManager?.startListening()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("lingua_optima_prefs", Context.MODE_PRIVATE)
        val persistence = SharedPreferencesTokenPersistence(prefs)
        val apiClient = LinguaOptimaApiClient(OkHttpTransport(), persistence)
        val controller = AppSessionController(apiClient)
        val drafts = OfflineDraftStore(File(filesDir, "offline_drafts.json"))

        viewModel = LinguaMobileViewModel(controller, drafts)
        speechManager = AndroidSpeechManager(
            context = this,
            onTranscriptReady = { transcript, durationSec ->
                val ref = viewModel.uiState.value.pronunciationPacks.firstOrNull()?.tongueTwister
                    ?: "Think carefully through every methodological hypothesis."
                viewModel.evaluatePronunciation(ref, transcript, durationSec)
            },
            onErrorMessage = { msg ->
                viewModel.evaluatePronunciation("", msg, 1)
            }
        )

        viewModel.bootstrapSession()

        setContent {
            LinguaMobileApp(
                viewModel = viewModel,
                onPickOcrImages = { pickImagesLauncher.launch(arrayOf("image/*")) },
                onStartMic = { audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO) }
            )
        }
    }

    override fun onDestroy() {
        speechManager?.stopListening()
        super.onDestroy()
    }
}
