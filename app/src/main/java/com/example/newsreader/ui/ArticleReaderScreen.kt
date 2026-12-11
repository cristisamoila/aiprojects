package com.example.newsreader.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.newsreader.util.summarizeArticle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

@Composable
fun AutoResizingText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    targetTextSize: TextUnit = 14.sp,
    minTextSize: TextUnit = 9.sp,
    maxLines: Int = 1
) {
    var textSize by remember(text) { mutableStateOf(targetTextSize) }
    var readyToDraw by remember(text) { mutableStateOf(false) }

    Text(
        text = text,
        modifier = modifier.drawWithContent {
            if (readyToDraw) {
                drawContent()
            }
        },
        color = color,
        fontSize = textSize,
        maxLines = maxLines,
        softWrap = false,
        onTextLayout = { textLayoutResult ->
            if (textLayoutResult.didOverflowWidth || textLayoutResult.didOverflowHeight) {
                if (textSize > minTextSize) {
                    textSize = (textSize.value - 0.5f).sp
                } else {
                    readyToDraw = true
                }
            } else {
                readyToDraw = true
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleReaderScreen(
    initialUrl: String,
    ttsReady: Boolean,
    speaking: Boolean,
    ttsError: String?,
    currentRange: IntRange?,
    text: String,
    isBookmarked: Boolean = false,
    onToggleBookmark: () -> Unit = {},
    onReadText: () -> Unit,
    onStopSpeaking: () -> Unit,
    onTextExtracted: (String) -> Unit,
    onNavigateBack: () -> Unit
) {
    BackHandler {
        onStopSpeaking()
        onNavigateBack()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Article Reader & Summarizer") },
            navigationIcon = {
                IconButton(onClick = {
                    onStopSpeaking()
                    onNavigateBack()
                }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Browser"
                    )
                }
            },
            actions = {
                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "Bookmark Article",
                        tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        )

        WebTextExtractorApp(
            initialUrl = initialUrl,
            ttsReady = ttsReady,
            speaking = speaking,
            ttsError = ttsError,
            currentRange = currentRange,
            text = text,
            onReadText = onReadText,
            onStopSpeaking = onStopSpeaking,
            onTextExtracted = onTextExtracted
        )
    }
}

@Composable
fun WebTextExtractorApp(
    initialUrl: String = "",
    ttsReady: Boolean,
    speaking: Boolean,
    ttsError: String?,
    currentRange: IntRange?,
    text: String,
    onReadText: () -> Unit,
    onStopSpeaking: () -> Unit,
    onTextExtracted: (String) -> Unit
) {
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var fullTextBackup by remember { mutableStateOf("") }
    var isSummaryView by remember { mutableStateOf(false) }

    LaunchedEffect(initialUrl) {
        if (initialUrl.isNotBlank()) {
            isLoading = true
        }
    }

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
    ) {
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("Web Page URL") },
            placeholder = { Text("https://example.com/article") },
            modifier = Modifier.fillMaxWidth(),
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

        // Calculate word count & estimated reading time (~200 words per minute)
        val wordCount = remember(text) {
            if (text.isBlank()) 0 else text.split("\\s+".toRegex()).count { it.isNotBlank() }
        }
        val readingTimeMinutes = remember(wordCount) {
            if (wordCount == 0) 0 else (wordCount / 200).coerceAtLeast(1)
        }

        if (text.isNotEmpty() && wordCount > 0 && !isLoading) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Timer,
                    contentDescription = "Reading time",
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Estimated reading time: ~$readingTimeMinutes min ($wordCount words)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        } else if (text.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { if (speaking) onStopSpeaking() else onReadText() },
                    modifier = Modifier.weight(1f),
                    enabled = ttsReady
                ) {
                    Icon(
                        imageVector = if (speaking) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    AutoResizingText(
                        text = if (speaking) "Pause" else if (currentRange != null) "Resume" else "Read",
                        targetTextSize = 14.sp,
                        minTextSize = 9.sp
                    )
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
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    AutoResizingText(
                        text = if (isSummaryView) "Full Article" else "Summary",
                        targetTextSize = 14.sp,
                        minTextSize = 9.sp
                    )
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
