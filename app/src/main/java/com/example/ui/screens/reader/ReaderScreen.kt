package com.example.ui.screens.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.BookFormat
import com.example.data.model.ReadingMode
import com.example.data.model.TapAction
import com.example.tts.OfflineTtsManager
import kotlin.math.roundToInt

@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showAppearanceSheet by remember { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var tappedParagraph by remember { mutableStateOf<Pair<Int, String>?>(null) }

    DisposableEffect(state.settings.keepScreenOn) {
        view.keepScreenOn = state.settings.keepScreenOn
        onDispose {
            view.keepScreenOn = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.flushReadingSession()
        }
    }

    LaunchedEffect(state.statusToast) {
        state.statusToast?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    BackHandler {
        when {
            state.isRsvpOpen -> viewModel.closeRsvpReader()
            state.showMenu -> viewModel.hideMenu()
            state.isAutoScrolling -> viewModel.stopAutoScroll()
            else -> onBack()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (!state.settings.volumeKeysTurnPages || event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    val parsed = state.parsedBook
                    when (event.key) {
                        Key.VolumeDown -> {
                            val totalCh = parsed?.chapters?.size ?: 1
                            if (state.book?.format == BookFormat.PDF) {
                                val next = (state.currentPageIndex + 1).coerceAtMost((state.pdfPageCount - 1).coerceAtLeast(0))
                                viewModel.updatePagePosition(0, next, state.pdfPageCount)
                            } else if (state.currentChapterIndex + 1 < totalCh) {
                                viewModel.goToChapter(state.currentChapterIndex + 1)
                            }
                            true
                        }
                        Key.VolumeUp -> {
                            if (state.book?.format == BookFormat.PDF) {
                                val prev = (state.currentPageIndex - 1).coerceAtLeast(0)
                                viewModel.updatePagePosition(0, prev, state.pdfPageCount)
                            } else if (state.currentChapterIndex > 0) {
                                viewModel.goToChapter(state.currentChapterIndex - 1)
                            }
                            true
                        }
                        else -> false
                    }
                }
            }
    ) {
        when {
            state.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            state.errorMessage != null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize().padding(24.dp)
                ) {
                    Text(state.errorMessage ?: "Error opening book", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onBack) { Text("Back to Library") }
                }
            }
            state.book?.format == BookFormat.PDF -> {
                PdfReaderView(
                    pageCount = state.pdfPageCount,
                    initialPage = state.currentPageIndex,
                    settings = state.settings,
                    strokesForCurrentPage = state.currentPdfStrokes,
                    renderPage = { pageIdx, w, crop -> viewModel.renderPdfPage(pageIdx, w, crop) },
                    onPageChanged = { pageIdx ->
                        viewModel.updatePagePosition(0, pageIdx, state.pdfPageCount)
                    },
                    onSaveStroke = { pageIdx, pts, colorHex, width, isHl ->
                        viewModel.savePdfInkStroke(pageIdx, pts, colorHex, width, isHl)
                    },
                    onUndoStroke = viewModel::undoLastPdfStroke,
                    onClearPageStrokes = viewModel::clearPdfPageStrokes,
                    onCycleColorMode = viewModel::cyclePdfColorMode,
                    onToggleAutoCrop = {
                        viewModel.updateSettings { it.copy(pdfAutoCropMargins = !it.pdfAutoCropMargins) }
                    },
                    onToggleMenu = viewModel::toggleMenu,
                    hideOverlayStrip = state.showMenu || state.showTtsBar,
                    modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                )
            }
            state.book?.format == BookFormat.CBZ -> {
                val pages = state.parsedBook?.imagePages.orEmpty()
                ComicReaderView(
                    imagePages = pages,
                    initialPage = state.currentPageIndex,
                    isRtl = state.settings.comicRtl,
                    onPageChanged = { idx -> viewModel.updatePagePosition(0, idx, pages.size) },
                    onToggleRtl = { viewModel.updateSettings { it.copy(comicRtl = !it.comicRtl) } },
                    onToggleMenu = viewModel::toggleMenu,
                    modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                )
            }
            else -> {
                val parsed = state.parsedBook
                val chapter = parsed?.chapters?.getOrNull(state.currentChapterIndex)
                if (parsed != null && chapter != null) {
                    EbookReaderCanvas(
                        chapter = chapter,
                        totalChapters = parsed.chapters.size,
                        initialPage = state.currentPageIndex,
                        settings = state.settings,
                        highlights = state.highlights,
                        isAutoScrolling = state.isAutoScrolling,
                        onPageChanged = { pageIdx, totalInChapter ->
                            viewModel.updatePagePosition(chapter.index, pageIdx, totalInChapter)
                        },
                        onRequestNextChapter = {
                            if (chapter.index + 1 < parsed.chapters.size) {
                                viewModel.goToChapter(chapter.index + 1, 0)
                            } else {
                                viewModel.showToast("End of book reached")
                            }
                        },
                        onRequestPrevChapter = {
                            if (chapter.index > 0) {
                                viewModel.goToChapter(chapter.index - 1, 0)
                            }
                        },
                        onTapAction = { action ->
                            when (action) {
                                TapAction.TOGGLE_MENU -> viewModel.toggleMenu()
                                TapAction.TOGGLE_NIGHT -> viewModel.toggleNightModeQuick()
                                TapAction.ADD_BOOKMARK -> viewModel.addQuickBookmark()
                                TapAction.TOGGLE_TTS -> viewModel.toggleTtsPlayer()
                                else -> Unit
                            }
                        },
                        onBlockTapped = { bIdx, text ->
                            if (state.showMenu) {
                                viewModel.hideMenu()
                            } else {
                                tappedParagraph = bIdx to text
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    )
                }
            }
        }

        // Blue-Light Warmth Overlay (passes touches through!)
        if (state.settings.blueLightFilterIntensity > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFFF9800).copy(alpha = state.settings.blueLightFilterIntensity * 0.45f))
            )
        }

        // Extra Software Dimming Overlay
        if (state.settings.softwareDimming > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = state.settings.softwareDimming))
            )
        }

        // Auto-Scroll floating control pill
        AnimatedVisibility(
            visible = state.isAutoScrolling,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 6.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text("Auto-Scroll", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = viewModel::stopAutoScroll) {
                        Icon(Icons.Default.Pause, contentDescription = "Stop auto scroll")
                    }
                }
            }
        }

        // Quick-access Floating Audio (TTS) Pill
        val canReadAloud = state.book != null && state.book?.format != BookFormat.CBZ
        AnimatedVisibility(
            visible = canReadAloud && !state.showMenu && !state.showTtsBar && !state.isLoading,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 10.dp, end = 14.dp)
        ) {
            Surface(
                onClick = viewModel::toggleTtsPlayer,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f),
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 6.dp,
                modifier = Modifier.testTag("reader_audio_fab")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Audio Read Aloud",
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Audio", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // TTS Mini Player
        AnimatedVisibility(
            visible = state.showTtsBar,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
        ) {
            TtsMiniPlayerBar(
                ttsState = state.ttsState,
                onPlayPause = {
                    if (state.ttsState.isPlaying) viewModel.ttsManager.pause()
                    else viewModel.ttsManager.playFrom()
                },
                onPrevSentence = { viewModel.ttsManager.previousSentence() },
                onNextSentence = { viewModel.ttsManager.nextSentence() },
                onRateChange = { rate ->
                    viewModel.ttsManager.setRateAndPitch(rate, state.settings.ttsPitch)
                    viewModel.updateSettings { it.copy(ttsSpeechRate = rate) }
                },
                onSleepTimer = { mins -> viewModel.ttsManager.startSleepTimer(mins) },
                onRetryEngine = {
                    viewModel.ttsManager.retryInitialize()
                    viewModel.ttsManager.playFrom()
                },
                onOpenTtsSettings = { OfflineTtsManager.openDeviceTtsSettings(context) },
                onClose = viewModel::toggleTtsPlayer
            )
        }

        // Top HUD Bar
        AnimatedVisibility(
            visible = state.showMenu,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                color = Color(0xEC131B2E),
                contentColor = Color(0xFFFBF7EE),
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("reader_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to library")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.book?.title ?: "",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val progress = state.book?.progressPercent?.roundToInt() ?: 0
                        Text(
                            text = "$progress% completed",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFE8B86D)
                        )
                    }
                    if (state.book?.format != BookFormat.CBZ) {
                        IconButton(
                            onClick = viewModel::toggleTtsPlayer,
                            modifier = Modifier.testTag("reader_audio_top_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Audio Read Aloud")
                        }
                        IconButton(onClick = { showSearchSheet = true }) {
                            Icon(Icons.Default.Search, contentDescription = "Search in book")
                        }
                    }
                    IconButton(onClick = { viewModel.addQuickBookmark() }) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = "Add bookmark")
                    }
                    IconButton(onClick = viewModel::toggleNightModeQuick) {
                        val isNight = state.settings.themeId in listOf("midnight", "oled", "nordic", "amber")
                        Icon(
                            imageVector = if (isNight) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Toggle day or night theme"
                        )
                    }
                }
            }
        }

        // Bottom HUD Toolbar
        AnimatedVisibility(
            visible = state.showMenu,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = Color(0xEC131B2E),
                contentColor = Color(0xFFFBF7EE),
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    // Chapter / Page Scrubber
                    val totalSections = when (state.book?.format) {
                        BookFormat.PDF -> state.pdfPageCount.coerceAtLeast(1)
                        BookFormat.CBZ -> (state.parsedBook?.imagePages?.size ?: 1).coerceAtLeast(1)
                        else -> (state.parsedBook?.chapters?.size ?: 1).coerceAtLeast(1)
                    }
                    val currentSection = when (state.book?.format) {
                        BookFormat.PDF, BookFormat.CBZ -> state.currentPageIndex
                        else -> state.currentChapterIndex
                    }

                    if (totalSections > 1) {
                        Slider(
                            value = currentSection.toFloat(),
                            onValueChange = { target ->
                                val idx = target.roundToInt().coerceIn(0, totalSections - 1)
                                if (state.book?.format == BookFormat.PDF || state.book?.format == BookFormat.CBZ) {
                                    viewModel.updatePagePosition(0, idx, totalSections)
                                } else {
                                    viewModel.goToChapter(idx, 0)
                                }
                            },
                            valueRange = 0f..(totalSections - 1).toFloat()
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        HudActionButton(
                            icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                            label = "Contents",
                            onClick = { showTocSheet = true }
                        )
                        if (state.book?.format != BookFormat.CBZ) {
                            HudActionButton(
                                icon = Icons.AutoMirrored.Filled.VolumeUp,
                                label = "Audio",
                                onClick = viewModel::toggleTtsPlayer
                            )
                        }
                        if (state.book?.format != BookFormat.PDF && state.book?.format != BookFormat.CBZ) {
                            HudActionButton(
                                icon = Icons.Default.FormatSize,
                                label = "Aa",
                                onClick = { showAppearanceSheet = true }
                            )
                            HudActionButton(
                                icon = Icons.Default.FlashOn,
                                label = "RSVP",
                                onClick = viewModel::openRsvpReader
                            )
                            HudActionButton(
                                icon = Icons.Default.VerticalAlignBottom,
                                label = if (state.isAutoScrolling) "Stop" else "Scroll",
                                onClick = {
                                    if (state.settings.readingMode != ReadingMode.CONTINUOUS_SCROLL) {
                                        viewModel.updateSettings { it.copy(readingMode = ReadingMode.CONTINUOUS_SCROLL) }
                                    }
                                    viewModel.toggleAutoScroll()
                                    viewModel.hideMenu()
                                }
                            )
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp)
        )
    }

    if (showAppearanceSheet) {
        AppearanceSettingsSheet(
            settings = state.settings,
            onUpdate = viewModel::updateSettings,
            onDismiss = { showAppearanceSheet = false }
        )
    }

    if (showTocSheet) {
        ContentsAndNotesSheet(
            toc = state.parsedBook?.toc.orEmpty(),
            currentChapterIndex = if (state.book?.format == BookFormat.PDF) state.currentPageIndex else state.currentChapterIndex,
            bookmarks = state.bookmarks,
            highlights = state.highlights,
            onSelectToc = { item ->
                if (state.book?.format == BookFormat.PDF || state.book?.format == BookFormat.CBZ) {
                    viewModel.updatePagePosition(0, item.chapterIndex, state.pdfPageCount)
                } else {
                    viewModel.goToChapter(item.chapterIndex, 0)
                }
            },
            onSelectBookmark = { bm ->
                if (state.book?.format == BookFormat.PDF || state.book?.format == BookFormat.CBZ) {
                    viewModel.updatePagePosition(0, bm.pageIndex, state.pdfPageCount)
                } else {
                    viewModel.goToChapter(bm.chapterIndex, bm.pageIndex)
                }
            },
            onDeleteBookmark = viewModel::deleteBookmark,
            onSelectHighlight = { hl -> viewModel.goToChapter(hl.chapterIndex, 0) },
            onDeleteHighlight = viewModel::deleteHighlight,
            onDismiss = { showTocSheet = false }
        )
    }

    if (showSearchSheet) {
        InBookSearchSheet(
            query = state.searchQuery,
            results = state.searchResults,
            onQueryChange = viewModel::searchInBook,
            onSelectMatch = { match ->
                if (state.book?.format == BookFormat.PDF) {
                    viewModel.updatePagePosition(0, match.chapterIndex, state.pdfPageCount)
                } else {
                    viewModel.goToChapter(match.chapterIndex, 0)
                }
            },
            onDismiss = { showSearchSheet = false }
        )
    }

    tappedParagraph?.let { (bIdx, pText) ->
        ParagraphActionSheet(
            paragraphText = pText,
            lookupWord = viewModel::lookupWord,
            onSaveWordToVocab = viewModel::saveWordToVocab,
            onSaveHighlight = { color, style, note ->
                viewModel.addHighlight(state.currentChapterIndex, bIdx, pText, color, style, note)
            },
            onDismiss = { tappedParagraph = null }
        )
    }

    if (state.isRsvpOpen) {
        val text = state.parsedBook?.chapters?.getOrNull(state.currentChapterIndex)?.plainText ?: ""
        RsvpSpeedReaderOverlay(
            text = text,
            onDismiss = viewModel::closeRsvpReader
        )
    }

    if (state.showEyeCareBreakDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissEyeCareDialog,
            title = { Text("20-20-20 Eye Care Break") },
            text = { Text("You have been reading for 20 minutes. Look at an object 20 feet away for 20 seconds to rest your eyes.") },
            confirmButton = {
                Button(onClick = viewModel::dismissEyeCareDialog) { Text("Resume Reading") }
            }
        )
    }
}

@Composable
private fun HudActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .padding(horizontal = 6.dp)
            .testTag("hud_${label.lowercase().replace(" ", "_")}")
    ) {
        IconButton(onClick = onClick) {
            Icon(icon, contentDescription = label, tint = Color(0xFFFBF7EE))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFD2C9B8)
        )
    }
}
