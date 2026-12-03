package com.example.newsreader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.util.*

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    private val isTtsReady = mutableStateOf(false)
    private val isSpeaking = mutableStateOf(false)
    private val showNoTtsDialog = mutableStateOf(false)
    private val ttsErrorMessage = mutableStateOf<String?>(null)
    
    // Voice and Style Settings
    private val availableVoices = mutableStateListOf<Voice>()
    private val selectedVoiceName = mutableStateOf<String?>(null)
    private var speechRate by mutableFloatStateOf(1.0f)
    
    // Article and Translation State
    private val extractedText = mutableStateOf("")
    private val isTextEnglish = mutableStateOf(false)
    
    // Track current reading position
    private val currentWordRange = mutableStateOf<IntRange?>(null)
    private var lastSpokenIndex = 0
    private var chunkOffsets = mutableMapOf<String, Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        initializeTts()

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box {
                        WebTextExtractorApp(
                            ttsReady = isTtsReady.value,
                            speaking = isSpeaking.value,
                            ttsError = ttsErrorMessage.value,
                            currentRange = currentWordRange.value,
                            voices = availableVoices,
                            selectedVoice = selectedVoiceName.value,
                            rate = speechRate,
                            text = extractedText.value,
                            isEnglish = isTextEnglish.value,
                            onReadText = { speakText() },
                            onStopSpeaking = { stopSpeaking() },
                            onTextExtracted = { newText ->
                                stopSpeaking()
                                resetSpokenIndex()
                                extractedText.value = newText
                                isTextEnglish.value = false
                            },
                            onTranslate = { newText ->
                                stopSpeaking()
                                resetSpokenIndex()
                                extractedText.value = newText
                                isTextEnglish.value = true
                            },
                            onSettingsChange = { voiceName, newRate ->
                                val rateChanged = speechRate != newRate
                                val voiceChanged = selectedVoiceName.value != voiceName
                                
                                selectedVoiceName.value = voiceName
                                speechRate = newRate
                                
                                tts?.setSpeechRate(newRate)
                                voiceName?.let { name ->
                                    tts?.voices?.find { it.name == name }?.let { tts?.voice = it }
                                }
                                
                                // Apply immediately if reading
                                if (isSpeaking.value && (rateChanged || voiceChanged)) {
                                    speakText()
                                }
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
                try {
                    tts?.voices?.let { 
                        availableVoices.clear()
                        availableVoices.addAll(it.filter { v -> !v.isNetworkConnectionRequired })
                    }
                } catch (e: Exception) {
                    Log.e("TTS", "Error getting voices", e)
                }
                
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
                            ttsErrorMessage.value = "TTS Error: $errorCode"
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
        
        val locale = if (isTextEnglish.value) Locale.US else Locale.getDefault()
        t.setLanguage(locale)
        
        selectedVoiceName.value?.let { name ->
            t.voices?.find { it.name == name }?.let { t.voice = it }
        }
        t.setSpeechRate(speechRate)

        val fullText = extractedText.value
        val textToSpeak = if (lastSpokenIndex > 0 && lastSpokenIndex < fullText.length) {
            fullText.substring(lastSpokenIndex)
        } else {
            fullText
        }
        
        val baseOffset = if (lastSpokenIndex > 0 && lastSpokenIndex < fullText.length) lastSpokenIndex else 0
        val sentences = textToSpeak.split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() }
        
        if (sentences.isEmpty()) {
            isSpeaking.value = false
            return
        }

        var currentChunk = ""
        var currentChunkOffset = 0
        val chunks = mutableListOf<Pair<String, Int>>()
        
        for (sentence in sentences) {
            if ((currentChunk + sentence).length < 3000) {
                currentChunk += if (currentChunk.isEmpty()) sentence else " $sentence"
            } else {
                if (currentChunk.isNotEmpty()) {
                    chunks.add(currentChunk to (baseOffset + currentChunkOffset))
                    currentChunkOffset += currentChunk.length + 1
                }
                currentChunk = sentence
            }
        }
        if (currentChunk.isNotEmpty()) chunks.add(currentChunk to (baseOffset + currentChunkOffset))

        for (i in chunks.indices) {
            val (chunkText, offset) = chunks[i]
            val utteranceId = if (i == chunks.size - 1) "chunk_last" else "chunk_$i"
            chunkOffsets[utteranceId] = offset
            val params = Bundle()
            params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
            t.speak(chunkText, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, params, utteranceId)
        }
    }

    private fun stopSpeaking() {
        tts?.stop()
        isSpeaking.value = false
    }

    fun resetSpokenIndex() {
        lastSpokenIndex = 0
        currentWordRange.value = null
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebTextExtractorApp(
    ttsReady: Boolean,
    speaking: Boolean,
    ttsError: String?,
    currentRange: IntRange?,
    voices: List<Voice>,
    selectedVoice: String?,
    rate: Float,
    text: String,
    isEnglish: Boolean,
    onReadText: () -> Unit,
    onStopSpeaking: () -> Unit,
    onTextExtracted: (String) -> Unit,
    onTranslate: (String) -> Unit,
    onSettingsChange: (String?, Float) -> Unit
) {
    var url by remember { mutableStateOf("https://") }
    var isLoading by remember { mutableStateOf(false) }
    var isTranslating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    
    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("Web Page URL") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            IconButton(onClick = { showSettings = true }) {
                Icon(Icons.Default.Settings, contentDescription = "Settings")
            }
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    isLoading = true
                    errorMessage = null
                    onStopSpeaking()
                },
                modifier = Modifier.weight(1f),
                enabled = !isLoading && url.isNotBlank()
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                } else {
                    Text("Extract")
                }
            }

            if (text.isNotEmpty()) {
                FilledTonalButton(
                    onClick = { if (speaking) onStopSpeaking() else onReadText() },
                    modifier = Modifier.wrapContentWidth(),
                    enabled = ttsReady
                ) {
                    Icon(imageVector = if (speaking) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (speaking) "Pause" else if (currentRange != null) "Resume" else "Read")
                }

                if (!isEnglish) {
                    FilledTonalButton(
                        onClick = {
                            coroutineScope.launch {
                                isTranslating = true
                                errorMessage = null
                                try {
                                    val options = TranslatorOptions.Builder()
                                        .setSourceLanguage(TranslateLanguage.ROMANIAN)
                                        .setTargetLanguage(TranslateLanguage.ENGLISH)
                                        .build()
                                    val translator = Translation.getClient(options)
                                    translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
                                    val translated = translator.translate(text).await()
                                    onTranslate(translated)
                                    translator.close()
                                } catch (e: Exception) {
                                    errorMessage = "Translation error: ${e.message}"
                                } finally {
                                    isTranslating = false
                                }
                            }
                        },
                        modifier = Modifier.wrapContentWidth(),
                        enabled = !isTranslating
                    ) {
                        if (isTranslating) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(imageVector = Icons.Default.Translate, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("EN")
                        }
                    }
                }
            }
        }

        if (errorMessage != null || ttsError != null) {
            Text(
                text = listOfNotNull(errorMessage, ttsError).joinToString("\n"),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        
        Surface(
            modifier = Modifier.fillMaxSize().weight(1f),
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.medium
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(8.dp).verticalScroll(rememberScrollState())) {
                val annotatedText = buildAnnotatedString {
                    append(if (text.isEmpty() && !isLoading && errorMessage == null) "No content." else text)
                    if (currentRange != null && currentRange.first >= 0 && currentRange.last <= length) {
                        addStyle(SpanStyle(background = Color.Yellow, color = Color.Black), currentRange.first, currentRange.last)
                    }
                }
                Text(text = annotatedText)
            }
        }
    }

    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }) {
            Column(modifier = Modifier.padding(16.dp).fillMaxWidth().navigationBarsPadding()) {
                Text("Settings", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(16.dp))
                
                Text("Speed: ${"%.1f".format(rate)}x")
                Slider(
                    value = rate,
                    onValueChange = { onSettingsChange(selectedVoice, it) },
                    valueRange = 0.5f..2.5f,
                    steps = 20
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                Text("Voice Profile")
                LazyColumn(modifier = Modifier.height(200.dp)) {
                    val currentLocale = if (isEnglish) Locale.US else Locale.getDefault()
                    val relevantVoices = voices.filter { it.locale.language == currentLocale.language }
                    
                    items(relevantVoices) { voice ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            RadioButton(selected = voice.name == selectedVoice, onClick = { onSettingsChange(voice.name, rate) })
                            Text(voice.name.replace(voice.locale.toString() + "-", ""))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    if (isLoading) {
        LaunchedEffect(url) {
            try {
                val newText = withContext(Dispatchers.IO) {
                    val formattedUrl = if (!url.startsWith("http")) "https://$url" else url
                    val doc = Jsoup.connect(formattedUrl).userAgent("Mozilla/5.0").timeout(10000).get()
                    doc.select("script, style, link, meta, noscript, header, footer, nav, aside").remove()
                    val noiseSelectors = listOf("[class*='ad-']", "[id*='ad-']", "[class*='ads']", "[id*='ads']", "[class*='banner']", "[id*='sidebar']", "[class*='social']", "[class*='share']", "[class*='comment']", "[class*='related']", "[class*='recommend']", "[class*='suggest']")
                    noiseSelectors.forEach { doc.select(it).remove() }
                    doc.select("article a, .article a, #article a").remove()
                    val article = doc.select("article").first() ?: doc.select("[class*='article']").first() ?: doc.select("[class*='content']").first() ?: doc.body()
                    article.select("p").filter { it.text().length < 20 }.forEach { it.remove() }
                    val paragraphs = article.select("p")
                    if (paragraphs.isNotEmpty()) paragraphs.joinToString("\n\n") { it.text() } else article.text()
                }
                onTextExtracted(newText)
            } catch (e: Exception) {
                errorMessage = "Error: ${e.message}"
            } finally {
                isLoading = false
            }
        }
    }
}
