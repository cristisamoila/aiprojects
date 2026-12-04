package com.example.newsreader

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.newsreader.ui.BbcBrowserScreen

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box {
                        BbcBrowserScreen(
                            initialUrl = "https://www.bbc.com/news",
                            onOpenArticleInReader = { articleUrl ->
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
