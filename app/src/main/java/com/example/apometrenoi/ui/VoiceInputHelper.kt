package com.example.apometrenoi.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.content.ContextCompat
import com.example.apometrenoi.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

fun parseVoiceIndexInput(input: String): String {
    if (input.isBlank()) return ""
    var processed = input.lowercase(Locale.ROOT)

    // Replace spoken decimal words with a dot
    processed = processed.replace("virgula", ".")
        .replace("virgulă", ".")
        .replace("punct", ".")
        .replace("point", ".")
        .replace("dot", ".")
        .replace("comma", ".")

    // Replace actual commas with dots
    processed = processed.replace(',', '.')

    // Remove spaces
    processed = processed.replace(" ", "")

    // Extract first valid numeric pattern (digits possibly containing one dot)
    val regex = Regex("""\d+(\.\d+)?""")
    val match = regex.find(processed)

    return match?.value ?: input.filter { it.isDigit() || (it == '.') }
}

class VoiceInputController(
    val isListeningFor: (MutableState<String>) -> Boolean,
    val startOrStopListening: (target: MutableState<String>, isNumericOnly: Boolean) -> Unit
)

@Composable
fun rememberVoiceInputController(): VoiceInputController {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var activeTarget by remember { mutableStateOf<MutableState<String>?>(null) }
    var activeIsNumeric by remember { mutableStateOf(true) }
    var isListening by remember { mutableStateOf(false) }

    var speechRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var silenceJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            silenceJob?.cancel()
            try {
                speechRecognizer?.destroy()
            } catch (_: Exception) {}
        }
    }

    fun stopListeningInternal() {
        silenceJob?.cancel()
        silenceJob = null
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
        isListening = false
        activeTarget = null
    }

    fun resetSilenceTimer() {
        silenceJob?.cancel()
        silenceJob = coroutineScope.launch {
            delay(1000L) // 1 second of quiet
            stopListeningInternal()
        }
    }

    val speechIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenResults = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spokenText = spokenResults?.firstOrNull()
            val target = activeTarget
            if (!spokenText.isNullOrBlank() && target != null) {
                val finalValue = if (activeIsNumeric) parseVoiceIndexInput(spokenText) else spokenText
                target.value = finalValue
            }
        }
        stopListeningInternal()
    }

    fun startListeningInternal(target: MutableState<String>, isNumericOnly: Boolean) {
        stopListeningInternal()

        activeTarget = target
        activeIsNumeric = isNumericOnly

        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    resetSilenceTimer()
                }
                override fun onBeginningOfSpeech() {
                    resetSilenceTimer()
                }
                override fun onRmsChanged(rmsdB: Float) {
                    if (rmsdB > 2.0f) {
                        resetSilenceTimer()
                    }
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    resetSilenceTimer()
                }
                override fun onError(error: Int) {
                    stopListeningInternal()
                }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull()
                    if (!text.isNullOrBlank() && activeTarget != null) {
                        val finalValue = if (activeIsNumeric) parseVoiceIndexInput(text) else text
                        activeTarget?.value = finalValue
                    }
                    stopListeningInternal()
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    resetSilenceTimer()
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull()
                    if (!text.isNullOrBlank() && activeTarget != null) {
                        val finalValue = if (activeIsNumeric) parseVoiceIndexInput(text) else text
                        activeTarget?.value = finalValue
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            try {
                recognizer.startListening(speechIntent)
                isListening = true
                resetSilenceTimer()
            } catch (_: Exception) {
                try {
                    speechLauncher.launch(speechIntent)
                } catch (_: Exception) {
                    Toast.makeText(context, context.getString(R.string.voice_input_not_supported), Toast.LENGTH_SHORT).show()
                    stopListeningInternal()
                }
            }
        } else {
            try {
                speechLauncher.launch(speechIntent)
            } catch (_: Exception) {
                Toast.makeText(context, context.getString(R.string.voice_input_not_supported), Toast.LENGTH_SHORT).show()
                stopListeningInternal()
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        val target = activeTarget
        if (isGranted && target != null) {
            startListeningInternal(target, activeIsNumeric)
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.voice_permission_denied),
                Toast.LENGTH_SHORT
            ).show()
            stopListeningInternal()
        }
    }

    return remember(isListening, activeTarget) {
        VoiceInputController(
            isListeningFor = { target -> isListening && activeTarget === target },
            startOrStopListening = { target, isNumericOnly ->
                if (isListening && activeTarget === target) {
                    stopListeningInternal()
                } else {
                    activeTarget = target
                    activeIsNumeric = isNumericOnly

                    val hasPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED

                    if (hasPermission) {
                        startListeningInternal(target, isNumericOnly)
                    } else {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            }
        )
    }
}

@Composable
fun VoiceMicButton(
    isListening: Boolean = false,
    onClick: () -> Unit
) {
    val alpha = if (isListening) {
        val infiniteTransition = rememberInfiniteTransition(label = "mic_blink")
        val animatedAlpha by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 0.2f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 400, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "mic_alpha"
        )
        animatedAlpha
    } else {
        1f
    }

    IconButton(onClick = onClick) {
        Icon(
            imageVector = if (isListening) Icons.Default.MicOff else Icons.Default.Mic,
            contentDescription = stringResource(R.string.voice_input_content_description),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.graphicsLayer { this.alpha = alpha }
        )
    }
}

@Composable
fun OutlinedTextFieldWithCursorAtEnd(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    var textFieldValueState by remember {
        mutableStateOf(
            TextFieldValue(
                text = value,
                selection = TextRange(value.length)
            )
        )
    }

    LaunchedEffect(value) {
        if (value != textFieldValueState.text) {
            textFieldValueState = TextFieldValue(
                text = value,
                selection = TextRange(value.length)
            )
        }
    }

    OutlinedTextField(
        value = textFieldValueState,
        onValueChange = { newValue ->
            textFieldValueState = newValue
            if (newValue.text != value) {
                onValueChange(newValue.text)
            }
        },
        label = label,
        placeholder = placeholder,
        modifier = modifier,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        trailingIcon = trailingIcon
    )
}
