package com.example.newsreader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import com.example.newsreader.ui.ArticleReaderScreen
import com.example.newsreader.viewmodel.ReaderViewModel
import java.util.Locale

class ReaderActivity : ComponentActivity() {

    companion object {
        const val EXTRA_ARTICLE_URL = "extra_article_url"
    }

    private val viewModel: ReaderViewModel by viewModels()

    private var tts: TextToSpeech? = null
    private val isTtsReady = mutableStateOf(false)
    private val isSpeaking = mutableStateOf(false)
    private val showNoTtsDialog = mutableStateOf(false)
    private val ttsErrorMessage = mutableStateOf<String?>(null)

    private var speechRate = 0.9f

    // Track current reading position
    private val currentWordRange = mutableStateOf<IntRange?>(null)
    private var lastSpokenIndex = 0
    private var chunkOffsets = mutableMapOf<String, Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val articleUrl = intent.getStringExtra(EXTRA_ARTICLE_URL) ?: "https://www.bbc.com/news"
        viewModel.loadArticle(articleUrl)

        initializeTts()

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val extractedText by viewModel.extractedText.collectAsState()
                    val isBookmarked by viewModel.isBookmarked.collectAsState()

                    Box {
                        ArticleReaderScreen(
                            initialUrl = articleUrl,
                            ttsReady = isTtsReady.value,
                            speaking = isSpeaking.value,
                            ttsError = ttsErrorMessage.value,
                            currentRange = currentWordRange.value,
                            text = extractedText,
                            isBookmarked = isBookmarked,
                            onToggleBookmark = { viewModel.toggleBookmark() },
                            onReadText = { speakText() },
                            onStopSpeaking = { stopSpeaking() },
                            onTextExtracted = { _ ->
                                stopSpeaking()
                                resetSpokenIndex()
                            },
                            onNavigateBack = {
                                finish()
                            }
                        )

                        if (showNoTtsDialog.value) {
                            AlertDialog(
                                onDismissRequest = { showNoTtsDialog.value = false },
                                title = { Text("TTS Engine Missing") },
                                text = { Text("A Text-to-Speech engine is required to read articles aloud. Would you like to install Google Speech Services?") },
                                confirmButton = {
                                    TextButton(onClick = {
                                        showNoTtsDialog.value = false
                                        try {
                                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.tts")))
                                        } catch (e: Exception) {
                                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.tts")))
                                        }
                                    }) {
                                        Text("Install")
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showNoTtsDialog.value = false }) {
                                        Text("Cancel")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun initializeTts() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.setSpeechRate(0.9f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        runOnUiThread { isSpeaking.value = true }
                    }

                    override fun onDone(utteranceId: String?) {
                        if (utteranceId?.endsWith("_last") == true) {
                            runOnUiThread { isSpeaking.value = false }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        runOnUiThread {
                            isSpeaking.value = false
                            ttsErrorMessage.value = "TTS Error"
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        runOnUiThread {
                            isSpeaking.value = false
                            val message = when (errorCode) {
                                TextToSpeech.ERROR_INVALID_REQUEST -> "TTS Error: Invalid input request."
                                TextToSpeech.ERROR_NETWORK -> "TTS Error: Network connection required for selected voice."
                                TextToSpeech.ERROR_NETWORK_TIMEOUT -> "TTS Error: Network timeout."
                                TextToSpeech.ERROR_NOT_INSTALLED_YET -> "TTS Error: Voice data missing or downloading."
                                TextToSpeech.ERROR_SYNTHESIS -> "TTS Error: Voice synthesis failed."
                                TextToSpeech.ERROR_SERVICE -> "TTS Error: TTS service unavailable."
                                else -> "TTS Engine Error ($errorCode)"
                            }
                            ttsErrorMessage.value = message
                        }
                    }

                    override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                        val offset = chunkOffsets[utteranceId] ?: 0
                        lastSpokenIndex = offset + start
                        runOnUiThread {
                            currentWordRange.value = (offset + start)..(offset + end)
                        }
                    }
                })
                isTtsReady.value = true
                if (tts?.engines?.isEmpty() == true) {
                    showNoTtsDialog.value = true
                }
            } else {
                showNoTtsDialog.value = true
            }
        }
    }

    private fun speakText() {
        val t = tts ?: return
        if (!isTtsReady.value) return

        t.stop()
        ttsErrorMessage.value = null
        chunkOffsets.clear()

        // Always use English for clear, natural speech output
        t.setLanguage(Locale.US)
        t.voices?.find { it.locale.language == "en" }?.let { voice ->
            try { t.voice = voice } catch (_: Exception) {}
        }
        t.setSpeechRate(speechRate)

        val fullText = viewModel.extractedText.value
        val textToSpeak = if (lastSpokenIndex > 0 && lastSpokenIndex < fullText.length) {
            fullText.substring(lastSpokenIndex)
        } else {
            fullText
        }

        val baseOffset = if (lastSpokenIndex > 0 && lastSpokenIndex < fullText.length) lastSpokenIndex else 0

        // Split text by paragraphs (lines separated by newlines)
        val rawParagraphs = textToSpeak.split("\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (rawParagraphs.isEmpty()) {
            isSpeaking.value = false
            return
        }

        val maxChunkLength = try {
            TextToSpeech.getMaxSpeechInputLength().coerceAtMost(1500)
        } catch (_: Exception) {
            1500
        }

        var isFirstUtterance = true
        var accumulatedOffset = baseOffset

        for (pIndex in rawParagraphs.indices) {
            val paragraph = rawParagraphs[pIndex]
            val sanitized = paragraph.replace("•", "").trim()
            if (sanitized.isBlank()) continue

            // Split long paragraphs into sentence chunks if necessary
            val sentences = sanitized.split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() }
            val chunks = mutableListOf<String>()
            var currentChunk = ""

            for (sentence in sentences) {
                if ((currentChunk + sentence).length < maxChunkLength) {
                    currentChunk += if (currentChunk.isEmpty()) sentence else " $sentence"
                } else {
                    if (currentChunk.isNotEmpty()) chunks.add(currentChunk)
                    currentChunk = if (sentence.length <= maxChunkLength) sentence else sentence.substring(0, maxChunkLength)
                }
            }
            if (currentChunk.isNotEmpty()) chunks.add(currentChunk)

            for (cIndex in chunks.indices) {
                val chunkText = chunks[cIndex]
                val isLastChunkInDoc = (pIndex == rawParagraphs.size - 1 && cIndex == chunks.size - 1)
                val utteranceId = if (isLastChunkInDoc) "chunk_last" else "chunk_${pIndex}_$cIndex"

                chunkOffsets[utteranceId] = accumulatedOffset
                accumulatedOffset += chunkText.length + 1

                val params = Bundle()
                params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)

                val queueMode = if (isFirstUtterance) {
                    isFirstUtterance = false
                    TextToSpeech.QUEUE_FLUSH
                } else {
                    TextToSpeech.QUEUE_ADD
                }

                t.speak(chunkText, queueMode, params, utteranceId)
            }

            // Insert a 1-second (1000ms) silent pause after each paragraph
            if (pIndex < rawParagraphs.size - 1) {
                val silenceId = "pause_$pIndex"
                t.playSilentUtterance(1000L, TextToSpeech.QUEUE_ADD, silenceId)
            }
        }
    }

    private fun stopSpeaking() {
        tts?.stop()
        isSpeaking.value = false
    }

    private fun resetSpokenIndex() {
        lastSpokenIndex = 0
        currentWordRange.value = null
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

fun detectLocaleFromUrl(url: String): Locale {
    val cleanUrl = url.lowercase().trim()
    val host = try {
        val uri = Uri.parse(cleanUrl)
        uri.host ?: cleanUrl
    } catch (_: Exception) {
        cleanUrl
    }

    return when {
        host.endsWith(".ro") || host.contains(".ro/") || cleanUrl.contains(".ro/") -> Locale("ro", "RO")
        host.endsWith(".uk") || host.contains(".co.uk") -> Locale.UK
        host.endsWith(".ca") -> Locale.CANADA
        host.endsWith(".au") -> Locale("en", "AU")
        else -> Locale.US
    }
}
