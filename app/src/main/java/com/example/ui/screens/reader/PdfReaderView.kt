package com.example.ui.screens.reader

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.PdfStrokeEntity
import com.example.data.model.InkPoint
import com.example.data.model.PdfColorMode
import com.example.data.model.ReaderSettings
import com.example.data.parser.PdfDocumentEngine
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PdfReaderView(
    pageCount: Int,
    initialPage: Int,
    settings: ReaderSettings,
    strokesForCurrentPage: List<PdfStrokeEntity>,
    renderPage: suspend (pageIndex: Int, widthPx: Int, autoCrop: Boolean) -> Bitmap?,
    onPageChanged: (Int) -> Unit,
    onSaveStroke: (pageIndex: Int, points: List<InkPoint>, colorHex: Long, strokeWidth: Float, isHighlighter: Boolean) -> Unit,
    onUndoStroke: () -> Unit,
    onClearPageStrokes: (Int) -> Unit,
    onCycleColorMode: () -> Unit,
    onToggleAutoCrop: () -> Unit,
    onToggleMenu: () -> Unit,
    hideOverlayStrip: Boolean = false,
    modifier: Modifier = Modifier
) {
    val safeCount = pageCount.coerceAtLeast(1)
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, safeCount - 1),
        pageCount = { safeCount }
    )
    val scope = rememberCoroutineScope()

    var isInkMode by remember { mutableStateOf(false) }
    var isHighlighterTool by remember { mutableStateOf(false) }
    var selectedInkColorHex by remember { mutableLongStateOf(0xFFE53935) }

    val inkPalette = listOf(0xFFE53935L, 0xFF1E88E5L, 0xFF43A047L, 0xFFFFB300L, 0xFF111111L)

    LaunchedEffect(pagerState.currentPage) {
        onPageChanged(pagerState.currentPage)
    }

    LaunchedEffect(initialPage) {
        if (initialPage in 0 until safeCount && initialPage != pagerState.currentPage) {
            pagerState.scrollToPage(initialPage)
        }
    }

    val bgColor = when (settings.pdfColorMode) {
        PdfColorMode.NIGHT_INVERT -> Color(0xFF0C0E14)
        PdfColorMode.SEPIA_PAPER -> Color(0xFFECE0CA)
        else -> Color(0xFF1E222B)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !isInkMode,
            modifier = Modifier.fillMaxSize()
        ) { pageIdx ->
            PdfSinglePageCanvas(
                pageIndex = pageIdx,
                settings = settings,
                isInkMode = isInkMode,
                isHighlighterTool = isHighlighterTool,
                inkColorHex = selectedInkColorHex,
                savedStrokes = if (pageIdx == pagerState.currentPage) strokesForCurrentPage else emptyList(),
                renderPage = renderPage,
                onSaveStroke = { pts ->
                    onSaveStroke(
                        pageIdx,
                        pts,
                        selectedInkColorHex,
                        if (isHighlighterTool) 26f else 6f,
                        isHighlighterTool
                    )
                },
                onTapCenter = onToggleMenu,
                onTapLeft = {
                    scope.launch {
                        if (pagerState.currentPage > 0) pagerState.animateScrollToPage(pagerState.currentPage - 1)
                    }
                },
                onTapRight = {
                    scope.launch {
                        if (pagerState.currentPage + 1 < safeCount) pagerState.animateScrollToPage(pagerState.currentPage + 1)
                    }
                }
            )
        }

        // Bottom floating PDF tool strip (hidden when Reader HUD or TTS bar is open)
        if (!hideOverlayStrip) Surface(
            color = Color(0xCC131B2E),
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                IconButton(onClick = onCycleColorMode) {
                    Icon(
                        Icons.Default.InvertColors,
                        contentDescription = "Cycle PDF color filter",
                        tint = if (settings.pdfColorMode != PdfColorMode.ORIGINAL) Color(0xFFE8B86D) else Color.White
                    )
                }
                IconButton(onClick = onToggleAutoCrop) {
                    Icon(
                        Icons.Default.Crop,
                        contentDescription = "Toggle margin auto-crop",
                        tint = if (settings.pdfAutoCropMargins) Color(0xFFE8B86D) else Color.White
                    )
                }
                IconButton(onClick = {
                    isInkMode = !isInkMode
                    if (!isInkMode) isHighlighterTool = false
                }) {
                    Icon(
                        Icons.Default.Draw,
                        contentDescription = "Toggle ink pen",
                        tint = if (isInkMode && !isHighlighterTool) Color(0xFFE8B86D) else Color.White
                    )
                }
                IconButton(onClick = {
                    if (isInkMode && isHighlighterTool) {
                        isInkMode = false
                    } else {
                        isInkMode = true
                        isHighlighterTool = true
                    }
                }) {
                    Icon(
                        Icons.Default.BorderColor,
                        contentDescription = "Toggle PDF highlighter",
                        tint = if (isInkMode && isHighlighterTool) Color(0xFFE8B86D) else Color.White
                    )
                }
                if (isInkMode) {
                    inkPalette.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (selectedInkColorHex == hex) 2.dp else 0.5.dp,
                                    color = Color.White,
                                    shape = CircleShape
                                )
                                .clickable { selectedInkColorHex = hex }
                        )
                    }
                    IconButton(onClick = onUndoStroke) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo stroke", tint = Color.White)
                    }
                    IconButton(onClick = { onClearPageStrokes(pagerState.currentPage) }) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear page ink", tint = Color(0xFFEF9A9A))
                    }
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${pagerState.currentPage + 1}/$safeCount",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFE8B86D),
                    modifier = Modifier.padding(end = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun PdfSinglePageCanvas(
    pageIndex: Int,
    settings: ReaderSettings,
    isInkMode: Boolean,
    isHighlighterTool: Boolean,
    inkColorHex: Long,
    savedStrokes: List<PdfStrokeEntity>,
    renderPage: suspend (pageIndex: Int, widthPx: Int, autoCrop: Boolean) -> Bitmap?,
    onSaveStroke: (List<InkPoint>) -> Unit,
    onTapCenter: () -> Unit,
    onTapLeft: () -> Unit,
    onTapRight: () -> Unit
) {
    var bitmap by remember(pageIndex, settings.pdfAutoCropMargins) { mutableStateOf<Bitmap?>(null) }
    var scale by remember(pageIndex) { mutableFloatStateOf(1f) }
    var offsetX by remember(pageIndex) { mutableFloatStateOf(0f) }
    var offsetY by remember(pageIndex) { mutableFloatStateOf(0f) }

    val activeStrokePoints = remember { mutableStateListOf<InkPoint>() }
    val density = LocalDensity.current

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize()
    ) {
        val targetWidthPx = with(density) { maxWidth.toPx().toInt().coerceIn(480, 1800) }

        LaunchedEffect(pageIndex, targetWidthPx, settings.pdfAutoCropMargins) {
            bitmap = renderPage(pageIndex, targetWidthPx, settings.pdfAutoCropMargins)
        }

        val currentBmp = bitmap
        if (currentBmp == null) {
            CircularProgressIndicator(color = Color(0xFFE8B86D))
        } else {
            val aspect = currentBmp.width.toFloat() / currentBmp.height.coerceAtLeast(1)
            val colorFilter = remember(settings.pdfColorMode) {
                PdfDocumentEngine.colorFilterFor(settings.pdfColorMode)?.asComposeColorFilter()
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspect)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offsetX
                        translationY = offsetY
                    }
                    .then(
                        if (isInkMode) {
                            Modifier.pointerInput(pageIndex, isHighlighterTool, inkColorHex) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        activeStrokePoints.clear()
                                        activeStrokePoints += InkPoint(
                                            (start.x / size.width).coerceIn(0f, 1f),
                                            (start.y / size.height).coerceIn(0f, 1f)
                                        )
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        activeStrokePoints += InkPoint(
                                            (change.position.x / size.width).coerceIn(0f, 1f),
                                            (change.position.y / size.height).coerceIn(0f, 1f)
                                        )
                                    },
                                    onDragEnd = {
                                        if (activeStrokePoints.size >= 2) {
                                            onSaveStroke(activeStrokePoints.toList())
                                        }
                                        activeStrokePoints.clear()
                                    },
                                    onDragCancel = { activeStrokePoints.clear() }
                                )
                            }
                        } else {
                            Modifier
                                .pointerInput(pageIndex) {
                                    detectTapGestures(
                                        onDoubleTap = {
                                            if (scale > 1.1f) {
                                                scale = 1f; offsetX = 0f; offsetY = 0f
                                            } else {
                                                scale = 2.1f
                                            }
                                        },
                                        onTap = { pos ->
                                            val w = size.width.toFloat()
                                            when {
                                                pos.x < w * 0.25f -> onTapLeft()
                                                pos.x > w * 0.75f -> onTapRight()
                                                else -> onTapCenter()
                                            }
                                        }
                                    )
                                }
                                .pointerInput(pageIndex) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                        scale = nextScale
                                        if (nextScale > 1.02f) {
                                            offsetX += pan.x
                                            offsetY += pan.y
                                        } else {
                                            offsetX = 0f
                                            offsetY = 0f
                                        }
                                    }
                                }
                        }
                    )
            ) {
                Image(
                    bitmap = currentBmp.asImageBitmap(),
                    contentDescription = "PDF page ${pageIndex + 1}",
                    contentScale = ContentScale.Fit,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize()
                )

                // Persistent Ink & Highlighter Overlay
                Canvas(modifier = Modifier.fillMaxSize()) {
                    savedStrokes.forEach { stroke ->
                        val pts = parsePoints(stroke.pointsSerialized)
                        if (pts.size >= 2) {
                            val path = Path().apply {
                                moveTo(pts.first().xNorm * size.width, pts.first().yNorm * size.height)
                                for (i in 1 until pts.size) {
                                    lineTo(pts[i].xNorm * size.width, pts[i].yNorm * size.height)
                                }
                            }
                            val c = Color(stroke.colorHex).copy(alpha = if (stroke.isHighlighter) 0.35f else 0.92f)
                            drawPath(
                                path = path,
                                color = c,
                                style = Stroke(
                                    width = stroke.strokeWidth,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }

                    if (activeStrokePoints.size >= 2) {
                        val path = Path().apply {
                            moveTo(activeStrokePoints.first().xNorm * size.width, activeStrokePoints.first().yNorm * size.height)
                            for (i in 1 until activeStrokePoints.size) {
                                lineTo(activeStrokePoints[i].xNorm * size.width, activeStrokePoints[i].yNorm * size.height)
                            }
                        }
                        val c = Color(inkColorHex).copy(alpha = if (isHighlighterTool) 0.35f else 0.92f)
                        drawPath(
                            path = path,
                            color = c,
                            style = Stroke(
                                width = if (isHighlighterTool) 26f else 6f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }
        }
    }
}

private fun parsePoints(serialized: String): List<InkPoint> {
    return serialized.split(";").mapNotNull { token ->
        val parts = token.split(",")
        if (parts.size == 2) {
            val x = parts[0].toFloatOrNull()
            val y = parts[1].toFloatOrNull()
            if (x != null && y != null) InkPoint(x, y) else null
        } else null
    }
}
