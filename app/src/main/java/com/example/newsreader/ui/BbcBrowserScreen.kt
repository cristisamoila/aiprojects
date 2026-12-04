package com.example.newsreader.ui

import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BbcBrowserScreen(
    initialUrl: String,
    onOpenArticleInReader: (String) -> Unit
) {
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var isLoadingPage by remember { mutableStateOf(false) }

    // Intercept hardware back button in browser screen to navigate back in WebView history
    BackHandler(enabled = webViewInstance?.canGoBack() == true) {
        webViewInstance?.goBack()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = "BBC News Browser",
                    style = MaterialTheme.typography.titleMedium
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
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Read Article")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        )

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
                            url?.let { currentUrl = it }
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            isLoadingPage = false
                            url?.let { currentUrl = it }
                        }

                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val targetUrl = request?.url?.toString() ?: return false
                            currentUrl = targetUrl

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

                            // Detect if target URL is an article page
                            val isArticle = actualUrl.contains("/articles/") ||
                                            actualUrl.contains("/article/") ||
                                            actualUrl.contains("/news/live/") ||
                                            actualUrl.contains("/live/") ||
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
}
