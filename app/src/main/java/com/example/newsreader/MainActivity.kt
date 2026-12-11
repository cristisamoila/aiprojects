package com.example.newsreader

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.example.newsreader.ui.BbcBrowserScreen
import com.example.newsreader.viewmodel.BrowserViewModel

class MainActivity : ComponentActivity() {

    private val browserViewModel: BrowserViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val savedSites by browserViewModel.savedSites.collectAsState()
                    val activeUrl by browserViewModel.activeUrl.collectAsState()

                    Box {
                        BbcBrowserScreen(
                            initialUrl = activeUrl,
                            savedSites = savedSites,
                            onSaveSite = { name, url ->
                                browserViewModel.saveSite(name, url)
                            },
                            onOpenArticleInReader = { articleUrl ->
                                browserViewModel.selectUrl(articleUrl)
                                openArticleReader(articleUrl)
                            }
                        )
                    }
                }
            }
        }
    }

    private fun openArticleReader(url: String) {
        val intent = Intent(this, ReaderActivity::class.java).apply {
            putExtra(ReaderActivity.EXTRA_ARTICLE_URL, url)
        }
        startActivity(intent)
    }
}
