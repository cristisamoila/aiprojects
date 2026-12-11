package com.example.newsreader.ui

import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.newsreader.data.local.NewsSiteEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BbcBrowserScreen(
    initialUrl: String,
    savedSites: List<NewsSiteEntity> = emptyList(),
    onSaveSite: (name: String, url: String) -> Unit = { _, _ -> },
    onOpenArticleInReader: (String) -> Unit
) {
    var inputUrl by remember { mutableStateOf(initialUrl) }
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var isLoadingPage by remember { mutableStateOf(false) }
    var showAddSiteDialog by remember { mutableStateOf(false) }
    var newSiteName by remember { mutableStateOf("") }

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    // Intercept hardware back button in browser screen to navigate back in WebView history
    BackHandler(enabled = webViewInstance?.canGoBack() == true) {
        webViewInstance?.goBack()
    }

    fun loadFormattedUrl(rawUrl: String) {
        var trimmed = rawUrl.trim()
        if (trimmed.isNotBlank()) {
            if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
                trimmed = "https://$trimmed"
            }
            inputUrl = trimmed
            currentUrl = trimmed
            webViewInstance?.loadUrl(trimmed)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                OutlinedTextField(
                    value = inputUrl,
                    onValueChange = { inputUrl = it },
                    placeholder = { Text("Search or type URL...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    textStyle = MaterialTheme.typography.bodyMedium,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            loadFormattedUrl(inputUrl)
                        }
                    )
                )
            },
            actions = {
                IconButton(onClick = { webViewInstance?.reload() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                }
                FilledTonalButton(
                    onClick = {
                        if (currentUrl.isNotBlank()) {
                            onOpenArticleInReader(currentUrl)
                        }
                    },
                    modifier = Modifier.padding(end = 4.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Read")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        )

        // Saved News Sites Filter Chips Row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(savedSites) { site ->
                    val isSelected = currentUrl.startsWith(site.url) || site.url.startsWith(currentUrl)
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            loadFormattedUrl(site.url)
                        },
                        label = { Text(site.name) },
                        leadingIcon = {
                            Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }

            IconButton(onClick = {
                newSiteName = ""
                showAddSiteDialog = true
            }) {
                Icon(Icons.Default.Add, contentDescription = "Add Current Site to Saved")
            }
        }

        if (isLoadingPage) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        javaScriptCanOpenWindowsAutomatically = true
                        setSupportMultipleWindows(false)
                        userAgentString = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            super.onPageStarted(view, url, favicon)
                            isLoadingPage = true
                            url?.let {
                                currentUrl = it
                                inputUrl = it
                            }
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            isLoadingPage = false
                            url?.let {
                                currentUrl = it
                                inputUrl = it
                            }
                        }

                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val targetUrl = request?.url?.toString() ?: return false
                            currentUrl = targetUrl
                            inputUrl = targetUrl

                            // If navigating on search query results page itself, let WebView handle it
                            if (targetUrl.contains("/search?") || targetUrl.contains("search?q=")) {
                                return false
                            }

                            // Decode redirected URLs like /search/click?url=https%3A%2F%2F...
                            var actualUrl = targetUrl
                            if (targetUrl.contains("/search/click") || targetUrl.contains("url=")) {
                                try {
                                    val uri = Uri.parse(targetUrl)
                                    val extractedUrl = uri.getQueryParameter("url") ?: uri.getQueryParameter("u")
                                    if (!extractedUrl.isNullOrBlank()) {
                                        actualUrl = Uri.decode(extractedUrl)
                                    }
                                } catch (_: Exception) {}
                            }

                            // Detect if target URL is an article page across news domains
                            val isArticle = actualUrl.contains("/articles/") ||
                                            actualUrl.contains("/article/") ||
                                            actualUrl.contains("/news/live/") ||
                                            actualUrl.contains("/live/") ||
                                            actualUrl.contains(".html") ||
                                            (actualUrl.contains("/news/") && actualUrl.length > 28 && actualUrl.contains("-")) ||
                                            (actualUrl.contains("/sport/") && actualUrl.length > 28 && actualUrl.contains("-")) ||
                                            (actualUrl.contains("/culture/") || actualUrl.contains("/travel/") || actualUrl.contains("/future/") || actualUrl.contains("/worklife/"))

                            if (isArticle && !actualUrl.endsWith("/news") && !actualUrl.endsWith("/sport")) {
                                onOpenArticleInReader(actualUrl)
                                return true
                            }
                            return false
                        }
                    }
                    loadUrl(initialUrl)
                    webViewInstance = this
                }
            },
            update = { webView ->
                webViewInstance = webView
            }
        )
    }

    if (showAddSiteDialog) {
        AlertDialog(
            onDismissRequest = { showAddSiteDialog = false },
            title = { Text("Save News Site") },
            text = {
                Column {
                    Text("Save this website to your quick launch bar:", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newSiteName,
                        onValueChange = { newSiteName = it },
                        label = { Text("Site Name (e.g. CNN)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "URL: $currentUrl",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAddSiteDialog = false
                        onSaveSite(newSiteName, currentUrl)
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddSiteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
