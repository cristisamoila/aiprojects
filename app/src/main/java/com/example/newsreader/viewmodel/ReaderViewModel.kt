package com.example.newsreader.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.newsreader.data.local.AppDatabase
import com.example.newsreader.data.local.BookmarkEntity
import com.example.newsreader.util.summarizeArticle
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

class ReaderViewModel(application: Application) : AndroidViewModel(application) {

    private val bookmarkDao = AppDatabase.getDatabase(application).bookmarkDao()

    private val _currentUrl = MutableStateFlow("")
    val currentUrl: StateFlow<String> = _currentUrl.asStateFlow()

    private val _extractedText = MutableStateFlow("")
    val extractedText: StateFlow<String> = _extractedText.asStateFlow()

    private val _fullTextBackup = MutableStateFlow("")

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _isSummaryView = MutableStateFlow(false)
    val isSummaryView: StateFlow<Boolean> = _isSummaryView.asStateFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val isBookmarked: StateFlow<Boolean> = _currentUrl.flatMapLatest { url ->
        if (url.isBlank()) flowOf(false) else bookmarkDao.isBookmarkedFlow(url)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val allBookmarks: StateFlow<List<BookmarkEntity>> = bookmarkDao.getAllBookmarks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun loadArticle(url: String) {
        if (url.isBlank() || (_currentUrl.value == url && _extractedText.value.isNotBlank())) return

        _currentUrl.value = url
        _isLoading.value = true
        _errorMessage.value = null
        _isSummaryView.value = false
        _fullTextBackup.value = ""

        viewModelScope.launch {
            try {
                // Check if bookmarked offline first
                val cached = withContext(Dispatchers.IO) { bookmarkDao.getBookmarkByUrl(url) }
                if (cached != null) {
                    _fullTextBackup.value = cached.fullText
                    _extractedText.value = cached.fullText
                    _isLoading.value = false
                    return@launch
                }

                val newText = withContext(Dispatchers.IO) {
                    var trimmed = url.trim()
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

                    doc.select("script, style, noscript, iframe, svg, option, button, form, nav, footer, header, aside, [role='navigation'], [role='banner'], [role='contentinfo']").remove()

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

                    val pageTitle = doc.select("article h1, .article-title, .post-title, h1").firstOrNull()?.text()?.trim()
                        ?: doc.title().trim()

                    val commercialFilterRegex = Regex(
                        "^(cite[sș]te [sș]i|vezi [sș]i|te-ar putea interesa|recomand[aă]ri|stiri similare|articole similare|" +
                        "read also|read more|don't miss|recommended|related articles|related stories|must read|also read|" +
                        "advertisement|sponsored|publicitate|promo|parteneriat|articol sponsorizat|comercial|" +
                        "aboneaz[aă]-te|subscribe|urm[aă]re[sș]te-ne|follow us|descarc[aă] aplica[tț]ia|download app|" +
                        "share this|distribution|toate drepturile|all rights reserved|copyright|cookie|privacy policy|terms of service).*",
                        RegexOption.IGNORE_CASE
                    )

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

                    if (bodyText.isBlank()) {
                        val metaDesc = doc.select("meta[property='og:description']").attr("content")
                            .ifBlank { doc.select("meta[name='description']").attr("content") }

                        if (metaDesc.isNotBlank() && !commercialFilterRegex.containsMatchIn(metaDesc)) {
                            bodyText = metaDesc
                        }
                    }

                    val cleanTitle = if (pageTitle.isNotBlank() && !commercialFilterRegex.containsMatchIn(pageTitle)) pageTitle else ""

                    if (cleanTitle.isNotBlank() && bodyText.isNotBlank() && !bodyText.startsWith(cleanTitle)) {
                        "$cleanTitle\n\n$bodyText"
                    } else {
                        bodyText.ifBlank { cleanTitle }
                    }
                }

                if (newText.isBlank()) {
                    _errorMessage.value = "No article text found on this web page."
                } else {
                    val isRomanianDomain = url.contains(".ro") || url.contains("zf.ro") || url.contains("digi24.ro") || url.contains("hotnews.ro")
                    var finalArticleText = newText

                    // Auto-translate Romanian articles to English so they are read out loud in clear English
                    if (isRomanianDomain) {
                        try {
                            val options = TranslatorOptions.Builder()
                                .setSourceLanguage(TranslateLanguage.ROMANIAN)
                                .setTargetLanguage(TranslateLanguage.ENGLISH)
                                .build()
                            val translator = Translation.getClient(options)
                            translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
                            val translated = translator.translate(newText).await()
                            translator.close()
                            if (translated.isNotBlank()) {
                                finalArticleText = translated
                            }
                        } catch (e: Exception) {
                            Log.e("Translation", "Auto translation to English failed", e)
                        }
                    }

                    _fullTextBackup.value = finalArticleText
                    _extractedText.value = finalArticleText
                }
            } catch (e: org.jsoup.HttpStatusException) {
                _errorMessage.value = when (e.statusCode) {
                    404 -> "Page not found (404). Please check that the URL link is complete and correct."
                    403 -> "Access denied (403). The website is blocking automated requests."
                    500, 502, 503 -> "Server error (${e.statusCode}). The website is currently unavailable."
                    else -> "HTTP error ${e.statusCode}: ${e.message}"
                }
            } catch (e: Exception) {
                _errorMessage.value = "Error extracting page: ${e.message ?: e.toString()}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun toggleSummaryView() {
        if (_isSummaryView.value) {
            if (_fullTextBackup.value.isNotEmpty()) {
                _extractedText.value = _fullTextBackup.value
            }
            _isSummaryView.value = false
        } else {
            if (_fullTextBackup.value.isEmpty()) {
                _fullTextBackup.value = _extractedText.value
            }
            val summary = summarizeArticle(_fullTextBackup.value)
            _extractedText.value = summary
            _isSummaryView.value = true
        }
    }

    fun toggleBookmark() {
        val url = _currentUrl.value
        val fullText = _fullTextBackup.value.ifBlank { _extractedText.value }
        if (url.isBlank() || fullText.isBlank()) return

        val title = fullText.lines().firstOrNull() ?: "Article"

        viewModelScope.launch(Dispatchers.IO) {
            if (isBookmarked.value) {
                bookmarkDao.deleteBookmarkByUrl(url)
            } else {
                val summary = summarizeArticle(fullText)
                val bookmark = BookmarkEntity(
                    url = url,
                    title = title,
                    fullText = fullText,
                    summaryText = summary
                )
                bookmarkDao.insertBookmark(bookmark)
            }
        }
    }

    fun deleteBookmark(url: String) {
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkDao.deleteBookmarkByUrl(url)
        }
    }
}
