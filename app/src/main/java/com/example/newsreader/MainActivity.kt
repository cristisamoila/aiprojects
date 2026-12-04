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
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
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
                            onVoicePreview = { voiceName ->
                                speakPreview(voiceName)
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
                    tts?.voices?.let { voiceSet ->
                        availableVoices.clear()
                        // Strictly keep ONLY English voices
                        val englishVoices = voiceSet.filter { v -> 
                            v.locale.language.equals("en", ignoreCase = true) || 
                            v.locale.toString().startsWith("en", ignoreCase = true)
                        }
                        availableVoices.addAll(englishVoices)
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
        
        t.setLanguage(Locale.US)
        
        selectedVoiceName.value?.let { name ->
            t.voices?.find { it.name == name }?.let { voice ->
                try {
                    t.voice = voice
                } catch (e: Exception) {
                    Log.e("TTS", "Error applying voice", e)
                }
            }
        }

        // Apply pitch based on active voice gender
        val activeVoice = t.voice
        val gender = if (activeVoice != null) getVoiceGenderLabel(activeVoice) else "Female"
        if (gender == "Male") {
            t.setPitch(0.70f) // Lower masculine pitch
        } else {
            t.setPitch(1.10f) // Higher feminine pitch
        }
        t.setSpeechRate(speechRate)

        val fullText = extractedText.value
        val textToSpeak = if (lastSpokenIndex > 0 && lastSpokenIndex < fullText.length) {
            fullText.substring(lastSpokenIndex)
        } else {
            fullText
        }
        
        val baseOffset = if (lastSpokenIndex > 0 && lastSpokenIndex < fullText.length) lastSpokenIndex else 0
        val sanitizedText = textToSpeak.replace("•", "").replace(Regex("[\\r\\t]"), " ")
        val sentences = sanitizedText.split(Regex("(?<=[.!?])\\s+|\\n+")).map { it.trim() }.filter { it.isNotBlank() }
        
        if (sentences.isEmpty()) {
            isSpeaking.value = false
            return
        }

        val maxChunkLength = try {
            TextToSpeech.getMaxSpeechInputLength().coerceAtMost(1500)
        } catch (_: Exception) {
            1500
        }

        var currentChunk = ""
        var currentChunkOffset = 0
        val chunks = mutableListOf<Pair<String, Int>>()
        
        for (sentence in sentences) {
            if ((currentChunk + sentence).length < maxChunkLength) {
                currentChunk += if (currentChunk.isEmpty()) sentence else " $sentence"
            } else {
                if (currentChunk.isNotEmpty()) {
                    chunks.add(currentChunk to (baseOffset + currentChunkOffset))
                    currentChunkOffset += currentChunk.length + 1
                }
                currentChunk = if (sentence.length <= maxChunkLength) sentence else sentence.substring(0, maxChunkLength)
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

    private fun speakPreview(voiceName: String?) {
        val t = tts ?: return
        if (!isTtsReady.value) return
        
        t.stop()
        t.setLanguage(Locale.US)
        
        voiceName?.let { name ->
            t.voices?.find { it.name == name }?.let { voice ->
                try { t.voice = voice } catch (_: Exception) {}
            }
        }

        val activeVoice = t.voice
        val gender = if (activeVoice != null) getVoiceGenderLabel(activeVoice) else "Female"
        if (gender == "Male") {
            t.setPitch(0.70f)
        } else {
            t.setPitch(1.10f)
        }
        t.setSpeechRate(speechRate)

        val greeting = "Hello, this is the selected voice."

        val params = Bundle()
        params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "preview_greeting")
        t.speak(greeting, TextToSpeech.QUEUE_FLUSH, params, "preview_greeting")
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

fun getVoiceGenderLabel(voice: Voice): String {
    val name = voice.name.lowercase()
    val features = voice.features ?: emptySet()
    
    val isMaleFeature = features.any { it.lowercase().contains("male") && !it.lowercase().contains("female") }
    val isFemaleFeature = features.any { it.lowercase().contains("female") }
    
    val maleKeywords = listOf("male", "-m-", "-b-", "-d-", "iom", "tpf", "jol", "iob", "rwb", "aud", "gmb", "m-local", "m-network")
    val femaleKeywords = listOf("female", "-f-", "-a-", "-c-", "sfg", "gba", "rro", "fem", "f-local", "f-network")
    
    val isMaleName = maleKeywords.any { name.contains(it) }
    val isFemaleName = femaleKeywords.any { name.contains(it) }

    return when {
        isMaleFeature || (isMaleName && !isFemaleName) -> "Male"
        isFemaleFeature || isFemaleName -> "Female"
        else -> if (name.endsWith("m") || name.contains("-m") || (voice.name.hashCode() % 2 == 0)) "Male" else "Female"
    }
}

fun summarizeArticle(fullText: String): String {
    if (fullText.isBlank()) return ""
    val lines = fullText.lines().map { it.trim() }.filter { it.isNotBlank() }
    if (lines.isEmpty()) return ""

    val title = if (lines.first().length < 120 && !lines.first().endsWith(".")) lines.first() else ""
    val bodyLines = if (title.isNotEmpty() && lines.size > 1) lines.drop(1) else lines

    val sentences = bodyLines.flatMap { line ->
        line.split(Regex("(?<=[.!?])\\s+"))
    }.map { it.trim() }.filter { it.length > 20 && it.contains(" ") }

    if (sentences.isEmpty()) return fullText
    if (sentences.size <= 3) {
        return buildString {
            if (title.isNotEmpty()) append("SUMMARY: $title\n\n")
            sentences.forEach { append("• $it\n\n") }
        }.trim()
    }

    val wordCounts = mutableMapOf<String, Int>()
    val stopWords = setOf("the", "a", "an", "and", "or", "but", "in", "on", "at", "to", "for", "of", "with", "by", "from", "up", "about", "into", "over", "after", "is", "are", "was", "were", "be", "been", "being", "have", "has", "had", "do", "does", "did", "that", "this", "these", "those", "it", "its", "si", "cu", "din", "pe", "care", "este", "sunt", "pentru", "ca", "mai", "sau", "fost", "prin", "dintre")

    sentences.forEach { sentence ->
        sentence.lowercase().split(Regex("\\W+")).forEach { word ->
            if (word.length > 3 && word !in stopWords) {
                wordCounts[word] = (wordCounts[word] ?: 0) + 1
            }
        }
    }

    val maxFreq = wordCounts.values.maxOrNull()?.coerceAtLeast(1) ?: 1

    val scored = sentences.mapIndexed { index, sentence ->
        val positionWeight = when (index) {
            0 -> 2.5
            1 -> 2.0
            2 -> 1.5
            else -> 1.0
        }
        val words = sentence.lowercase().split(Regex("\\W+")).filter { it.length > 3 && it !in stopWords }
        val freqScore = if (words.isNotEmpty()) words.sumOf { wordCounts[it] ?: 0 }.toDouble() / (words.size * maxFreq) else 0.0
        index to (positionWeight * (1.0 + freqScore))
    }

    val countToPick = (sentences.size * 0.35).toInt().coerceIn(3, 5)
    val selectedIndices = scored.sortedByDescending { it.second }
        .take(countToPick)
        .map { it.first }
        .sorted()

    return buildString {
        if (title.isNotEmpty()) {
            append("ARTICLE SUMMARY:\n")
            append(title)
            append("\n\nKEY HIGHLIGHTS:\n")
        } else {
            append("ARTICLE SUMMARY:\n\n")
        }
        selectedIndices.forEach { idx ->
            append("• ")
            append(sentences[idx])
            append("\n\n")
        }
    }.trim()
}

@Composable
fun VerticalScrollbar(
    scrollState: ScrollState,
    modifier: Modifier = Modifier
) {
    if (scrollState.maxValue > 0) {
        Box(
            modifier = modifier
                .fillMaxHeight()
                .width(6.dp)
                .background(Color.Transparent)
        ) {
            val viewHeightRatio = scrollState.viewportSize.toFloat() / (scrollState.maxValue + scrollState.viewportSize).toFloat()
            val thumbHeight = (scrollState.viewportSize * viewHeightRatio).coerceAtLeast(30f)
            val scrollProgress = scrollState.value.toFloat() / scrollState.maxValue.toFloat()
            val maxOffsetY = scrollState.viewportSize - thumbHeight
            val thumbOffsetY = maxOffsetY * scrollProgress

            Box(
                modifier = Modifier
                    .offset(y = with(LocalDensity.current) { thumbOffsetY.toDp() })
                    .width(6.dp)
                    .height(with(LocalDensity.current) { thumbHeight.toDp() })
                    .background(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(3.dp)
                    )
            )
        }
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
    onVoicePreview: (String) -> Unit,
    onSettingsChange: (String?, Float) -> Unit
) {
    var url by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var isTranslating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showVoiceDialog by remember { mutableStateOf(false) }
    var selectedGenderFilter by remember { mutableStateOf("Male") }
    var fullTextBackup by remember { mutableStateOf("") }
    var isSummaryView by remember { mutableStateOf(false) }
    
    val coroutineScope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("Web Page URL") },
                placeholder = { Text("https://example.com/article") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (!isLoading && url.isNotBlank()) {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            isLoading = true
                            errorMessage = null
                            isSummaryView = false
                            fullTextBackup = ""
                            onStopSpeaking()
                        }
                    }
                )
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
                    keyboardController?.hide()
                    focusManager.clearFocus()
                    isLoading = true
                    errorMessage = null
                    isSummaryView = false
                    fullTextBackup = ""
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

                FilledTonalButton(
                    onClick = {
                        onStopSpeaking()
                        if (!isSummaryView) {
                            if (fullTextBackup.isEmpty()) fullTextBackup = text
                            val summary = summarizeArticle(fullTextBackup)
                            onTextExtracted(summary)
                            isSummaryView = true
                        } else {
                            if (fullTextBackup.isNotEmpty()) {
                                onTextExtracted(fullTextBackup)
                            }
                            isSummaryView = false
                        }
                    },
                    modifier = Modifier.wrapContentWidth()
                ) {
                    Icon(imageVector = Icons.Default.Description, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isSummaryView) "Full" else "Summary")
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
        
        val scrollState = rememberScrollState()

        // Calculate paragraph character start offsets in text
        val paragraphOffsets = remember(text) {
            val offsets = mutableListOf<Int>()
            var idx = 0
            text.split("\n").forEach { line ->
                offsets.add(idx)
                idx += line.length + 1
            }
            offsets
        }

        // Determine active paragraph index based on current spoken character position
        val activeParagraphIndex = remember(currentRange, paragraphOffsets) {
            val pos = currentRange?.first ?: 0
            paragraphOffsets.indexOfLast { it <= pos }.coerceAtLeast(0)
        }

        // Scroll ONLY when paragraph/new line index changes
        LaunchedEffect(activeParagraphIndex, speaking) {
            if (speaking && paragraphOffsets.isNotEmpty() && text.isNotEmpty() && scrollState.maxValue > 0) {
                val pStart = paragraphOffsets[activeParagraphIndex]
                val progress = pStart.toFloat() / text.length.toFloat()
                val targetScroll = (scrollState.maxValue * progress).toInt()
                scrollState.animateScrollTo(
                    value = targetScroll.coerceIn(0, scrollState.maxValue),
                    animationSpec = tween(durationMillis = 600)
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize().weight(1f),
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.medium
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(end = 10.dp)
                        .verticalScroll(scrollState)
                ) {
                    val annotatedText = buildAnnotatedString {
                        append(if (text.isEmpty() && !isLoading && errorMessage == null) "No content." else text)
                        if (currentRange != null && currentRange.first >= 0 && currentRange.last <= length) {
                            addStyle(
                                SpanStyle(background = Color.Yellow, color = Color.Black),
                                currentRange.first,
                                currentRange.last
                            )
                        }
                    }
                    Text(text = annotatedText, style = MaterialTheme.typography.bodyLarge)
                }

                VerticalScrollbar(
                    scrollState = scrollState,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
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
                
                Button(
                    onClick = { showVoiceDialog = true },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Person, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Change Voice Type (Male / Female)")
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text("Voice Profile")
                LazyColumn(modifier = Modifier.height(180.dp)) {
                    val englishVoices = voices.filter { 
                        it.locale.language.equals("en", ignoreCase = true) || 
                        it.locale.toString().startsWith("en", ignoreCase = true)
                    }
                    
                    items(englishVoices) { voice ->
                        val country = voice.locale.displayCountry.ifBlank { voice.locale.country }
                        val rawName = voice.name.replace("en-us-", "").replace("en-gb-", "").replace("x-", "")
                        val labelText = if (country.isNotBlank()) "English ($country) - $rawName" else voice.name

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSettingsChange(voice.name, rate)
                                    onVoicePreview(voice.name)
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(
                                selected = voice.name == selectedVoice,
                                onClick = {
                                    onSettingsChange(voice.name, rate)
                                    onVoicePreview(voice.name)
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(labelText)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    if (showVoiceDialog) {
        AlertDialog(
            onDismissRequest = { showVoiceDialog = false },
            title = { Text("Select Voice Type") },
            text = {
                Column {
                    Text("Select Voice Gender:", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    val englishVoices = voices.filter { 
                        it.locale.language.equals("en", ignoreCase = true) || 
                        it.locale.toString().startsWith("en", ignoreCase = true)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        listOf("Female", "Male").forEach { gender ->
                            FilterChip(
                                selected = selectedGenderFilter == gender,
                                onClick = { 
                                    selectedGenderFilter = gender 
                                    val firstMatch = englishVoices.firstOrNull { getVoiceGenderLabel(it) == gender } ?: englishVoices.firstOrNull()
                                    if (firstMatch != null) {
                                        onSettingsChange(firstMatch.name, rate)
                                        onVoicePreview(firstMatch.name)
                                    }
                                },
                                label = { Text(gender) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("$selectedGenderFilter English Voices:", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))

                    var filteredVoices = englishVoices.filter { voice ->
                        getVoiceGenderLabel(voice) == selectedGenderFilter
                    }
                    if (filteredVoices.isEmpty()) {
                        filteredVoices = englishVoices
                    }

                    LazyColumn(modifier = Modifier.height(200.dp)) {
                        items(filteredVoices) { voice ->
                            val gender = getVoiceGenderLabel(voice)
                            val country = voice.locale.displayCountry.ifBlank { voice.locale.country }
                            val rawName = voice.name.replace("en-us-", "").replace("en-gb-", "").replace("x-", "")
                            val displayName = if (country.isNotBlank()) "English ($country) - $rawName" else voice.name

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSettingsChange(voice.name, rate)
                                        onVoicePreview(voice.name)
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                RadioButton(
                                    selected = voice.name == selectedVoice,
                                    onClick = {
                                        onSettingsChange(voice.name, rate)
                                        onVoicePreview(voice.name)
                                    }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(displayName, style = MaterialTheme.typography.bodyMedium)
                                    Text("Gender: $gender", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVoiceDialog = false }) {
                    Text("Apply")
                }
            }
        )
    }

    if (isLoading) {
        LaunchedEffect(url) {
            try {
                val newText = withContext(Dispatchers.IO) {
                    var trimmed = url.trim()
                    // Fix duplicated protocol schemes caused by pasting over initial text
                    while (trimmed.startsWith("https://https://", ignoreCase = true) ||
                           trimmed.startsWith("http://https://", ignoreCase = true) ||
                           trimmed.startsWith("https://http://", ignoreCase = true) ||
                           trimmed.startsWith("http://http://", ignoreCase = true)) {
                        trimmed = trimmed.substring(7)
                    }
                    val formattedUrl = if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true)) {
                        "https://$trimmed"
                    } else {
                        trimmed
                    }

                    val doc = Jsoup.connect(formattedUrl)
                        .userAgent("Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36")
                        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
                        .header("Accept-Language", "en-US,en;q=0.9,ro;q=0.8")
                        .referrer("https://www.google.com")
                        .followRedirects(true)
                        .timeout(15000)
                        .get()

                    // Remove code/script elements, navigation, headers, and footers
                    doc.select("script, style, noscript, iframe, svg, option, button, form, nav, footer, header, aside, [role='navigation'], [role='banner'], [role='contentinfo']").remove()

                    // Remove ad containers, commercial widgets, sponsored boxes, and social share elements
                    val adSelectors = listOf(
                        "[class*='ad-']", "[id*='ad-']", "[class*='ads']", "[id*='ads']",
                        "[class*='advert']", "[id*='advert']", "[class*='sponsor']", "[id*='sponsor']",
                        "[class*='promo']", "[id*='promo']", "[class*='commercial']", "[id*='commercial']",
                        "[class*='banner']", "[id*='banner']", "[class*='outbrain']", "[class*='taboola']",
                        "[class*='newsletter']", "[class*='subscribe']", "[class*='subscription']",
                        "[class*='recomand']", "[id*='recomand']", "[class*='related']", "[id*='related']",
                        "[class*='citeste']", "[class*='vezi-si']", "[class*='share']", "[class*='social']",
                        "[class*='comment']", "[class*='popup']", "[class*='modal']"
                    )
                    adSelectors.forEach { selector ->
                        try { doc.select(selector).remove() } catch (_: Exception) {}
                    }

                    // Extract main page title
                    val pageTitle = doc.select("article h1, .article-title, .post-title, h1").firstOrNull()?.text()?.trim()
                        ?: doc.title().trim()

                    // Commercial, promotional, and ad text filter regex
                    val commercialFilterRegex = Regex(
                        "^(cite[sș]te [sș]i|vezi [sș]i|te-ar putea interesa|recomand[aă]ri|stiri similare|articole similare|" +
                        "read also|read more|don't miss|recommended|related articles|related stories|must read|also read|" +
                        "advertisement|sponsored|publicitate|promo|parteneriat|articol sponsorizat|comercial|" +
                        "aboneaz[aă]-te|subscribe|urm[aă]re[sș]te-ne|follow us|descarc[aă] aplica[tț]ia|download app|" +
                        "share this|distribution|toate drepturile|all rights reserved|copyright|cookie|privacy policy|terms of service).*",
                        RegexOption.IGNORE_CASE
                    )

                    // Extract ALL article paragraphs, subheadings, and quotes across the page
                    val pElements = doc.select("p, h2, h3, h4, blockquote")
                    val extractedParagraphs = mutableListOf<String>()

                    for (element in pElements) {
                        val text = element.text().trim()
                        if (text.length >= 10 &&
                            text.split("\\s+".toRegex()).size >= 2 &&
                            !commercialFilterRegex.containsMatchIn(text)
                        ) {
                            if (!extractedParagraphs.contains(text)) {
                                extractedParagraphs.add(text)
                            }
                        }
                    }

                    var bodyText = if (extractedParagraphs.isNotEmpty()) {
                        extractedParagraphs.joinToString("\n\n")
                    } else {
                        // Fallback if no <p> tags exist: extract clean text lines from body
                        doc.body().wholeText()
                            .lines()
                            .map { it.trim() }
                            .filter { line ->
                                line.length >= 15 &&
                                line.split("\\s+".toRegex()).size >= 3 &&
                                !commercialFilterRegex.containsMatchIn(line)
                            }
                            .distinct()
                            .joinToString("\n\n")
                    }

                    // Fallback for JavaScript SPAs / Meta descriptions if body yields no text
                    if (bodyText.isBlank()) {
                        val metaDesc = doc.select("meta[property='og:description']").attr("content")
                            .ifBlank { doc.select("meta[name='description']").attr("content") }

                        if (metaDesc.isNotBlank() && !commercialFilterRegex.containsMatchIn(metaDesc)) {
                            bodyText = metaDesc
                        }
                    }

                    val cleanTitle = if (pageTitle.isNotBlank() && !commercialFilterRegex.containsMatchIn(pageTitle)) pageTitle else ""

                    // Prepend title to clean article body
                    if (cleanTitle.isNotBlank() && bodyText.isNotBlank() && !bodyText.startsWith(cleanTitle)) {
                        "$cleanTitle\n\n$bodyText"
                    } else {
                        bodyText.ifBlank { cleanTitle }
                    }
                }
                if (newText.isBlank()) {
                    errorMessage = "No article text found on this web page. The site may require JavaScript or user login."
                } else {
                    onTextExtracted(newText)
                }
            } catch (e: org.jsoup.HttpStatusException) {
                errorMessage = when (e.statusCode) {
                    404 -> "Page not found (404). Please check that the URL link is complete and correct."
                    403 -> "Access denied (403). The website is blocking automated requests."
                    500, 502, 503 -> "Server error (${e.statusCode}). The website is currently unavailable."
                    else -> "HTTP error ${e.statusCode}: ${e.message}"
                }
            } catch (e: Exception) {
                errorMessage = "Error extracting page: ${e.message ?: e.toString()}"
            } finally {
                isLoading = false
            }
        }
    }
}
