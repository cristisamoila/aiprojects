package com.example.newsreader.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.newsreader.data.local.AppDatabase
import com.example.newsreader.data.local.NewsSiteEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val newsSiteDao = AppDatabase.getDatabase(application).newsSiteDao()

    val savedSites: StateFlow<List<NewsSiteEntity>> = newsSiteDao.getAllNewsSites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeUrl = MutableStateFlow("https://www.bbc.com/news")
    val activeUrl: StateFlow<String> = _activeUrl.asStateFlow()

    init {
        seedDefaultSites()
    }

    private fun seedDefaultSites() {
        viewModelScope.launch(Dispatchers.IO) {
            val defaults = listOf(
                NewsSiteEntity(url = "https://www.bbc.com/news", name = "BBC News", timestamp = 1L),
                NewsSiteEntity(url = "https://www.cnn.com", name = "CNN", timestamp = 2L),
                NewsSiteEntity(url = "https://www.reuters.com", name = "Reuters", timestamp = 3L),
                NewsSiteEntity(url = "https://www.theguardian.com", name = "The Guardian", timestamp = 4L),
                NewsSiteEntity(url = "https://www.digi24.ro", name = "Digi24", timestamp = 5L),
                NewsSiteEntity(url = "https://www.hotnews.ro", name = "HotNews", timestamp = 6L),
                NewsSiteEntity(url = "https://www.zf.ro", name = "ZF.ro", timestamp = 7L)
            )
            newsSiteDao.insertAll(defaults)
        }
    }

    fun selectUrl(url: String) {
        if (url.isNotBlank()) {
            _activeUrl.value = url
        }
    }

    fun saveSite(name: String, url: String) {
        if (url.isBlank()) return
        val cleanName = name.ifBlank { UriDomainExtractor.extractDomain(url) }
        viewModelScope.launch(Dispatchers.IO) {
            val entity = NewsSiteEntity(
                url = url.trim(),
                name = cleanName,
                timestamp = System.currentTimeMillis()
            )
            newsSiteDao.insertNewsSite(entity)
        }
    }

    fun deleteSite(url: String) {
        viewModelScope.launch(Dispatchers.IO) {
            newsSiteDao.deleteNewsSiteByUrl(url)
        }
    }
}

object UriDomainExtractor {
    fun extractDomain(url: String): String {
        return try {
            val cleaned = url.replace("https://", "").replace("http://", "").replace("www.", "")
            cleaned.substringBefore("/").ifBlank { "News Site" }
        } catch (_: Exception) {
            "News Site"
        }
    }
}
