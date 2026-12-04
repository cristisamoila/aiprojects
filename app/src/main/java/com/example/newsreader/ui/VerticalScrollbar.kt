package com.example.newsreader.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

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
