package com.example.ui.screens.reader

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ComicReaderView(
    imagePages: List<String>,
    initialPage: Int,
    isRtl: Boolean,
    onPageChanged: (Int) -> Unit,
    onToggleRtl: () -> Unit,
    onToggleMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val displayList = remember(imagePages, isRtl) {
        if (isRtl) imagePages.reversed() else imagePages
    }
    val safeCount = displayList.size.coerceAtLeast(1)
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, safeCount - 1),
        pageCount = { safeCount }
    )

    LaunchedEffect(pagerState.currentPage, isRtl) {
        val logicalIdx = if (isRtl) (safeCount - 1 - pagerState.currentPage) else pagerState.currentPage
        onPageChanged(logicalIdx.coerceIn(0, safeCount - 1))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { pageIdx ->
            var scale by remember(pageIdx) { mutableFloatStateOf(1f) }
            var offsetX by remember(pageIdx) { mutableFloatStateOf(0f) }
            var offsetY by remember(pageIdx) { mutableFloatStateOf(0f) }

            val imgFile = displayList.getOrNull(pageIdx)?.let { File(it) }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(pageIdx) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.1f) {
                                    scale = 1f; offsetX = 0f; offsetY = 0f
                                } else {
                                    scale = 2.0f
                                }
                            },
                            onTap = { onToggleMenu() }
                        )
                    }
                    .pointerInput(pageIdx) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val next = (scale * zoom).coerceIn(1f, 3.5f)
                            scale = next
                            if (next > 1.02f) {
                                offsetX += pan.x
                                offsetY += pan.y
                            } else {
                                offsetX = 0f
                                offsetY = 0f
                            }
                        }
                    }
            ) {
                if (imgFile != null && imgFile.exists()) {
                    AsyncImage(
                        model = imgFile,
                        contentDescription = "Comic page ${pageIdx + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offsetX
                                translationY = offsetY
                            }
                    )
                }
            }
        }

        Surface(
            color = Color(0xCC131B2E),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                IconButton(onClick = onToggleRtl) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = "Toggle Manga RTL", tint = Color(0xFFE8B86D))
                }
                Text(
                    text = if (isRtl) "Manga RTL" else "Standard LTR",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
                Text(
                    text = "• ${pagerState.currentPage + 1}/$safeCount",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFE8B86D)
                )
            }
        }
    }
}
