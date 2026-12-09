package com.example.ui.screens.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.DictionaryEntry
import com.example.data.local.entity.BookmarkEntity
import com.example.data.local.entity.HighlightEntity
import com.example.data.model.HighlightColor
import com.example.data.model.HighlightStyle
import com.example.data.model.PageTurnAnimation
import com.example.data.model.ReaderFontFamily
import com.example.data.model.ReaderSettings
import com.example.data.model.ReaderThemes
import com.example.data.model.ReadingMode
import com.example.data.model.SearchMatch
import com.example.data.model.TextAlignOption
import com.example.data.model.TocItem
import com.example.tts.TtsUiState
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSettingsSheet(
    settings: ReaderSettings,
    onUpdate: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text("Typography & Paper", style = MaterialTheme.typography.titleLarge)

            // Themes
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(ReaderThemes.presets) { preset ->
                    val selected = !settings.useCustomColors && settings.themeId == preset.id
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            onUpdate { it.copy(themeId = preset.id, useCustomColors = false) }
                        }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(preset.backgroundColor)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                        ) {
                            Text("Aa", color = preset.textColor, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(preset.name, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Fonts
            Text("Typeface", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ReaderFontFamily.entries) { font ->
                    FilterChip(
                        selected = settings.fontFamily == font,
                        onClick = { onUpdate { it.copy(fontFamily = font) } },
                        label = { Text(font.displayName) }
                    )
                }
            }

            // Font Size & Line Height
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Font Size: ${settings.fontSizeSp.roundToInt()}sp", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = settings.fontSizeSp,
                        onValueChange = { v -> onUpdate { it.copy(fontSizeSp = v) } },
                        valueRange = 12f..34f
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Line Spacing: ${String.format(Locale.US, "%.2f", settings.lineHeightMultiplier)}x", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = settings.lineHeightMultiplier,
                        onValueChange = { v -> onUpdate { it.copy(lineHeightMultiplier = v) } },
                        valueRange = 1.15f..2.1f
                    )
                }
            }

            // Margins & Paragraph spacing
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Margins: ${settings.horizontalMarginDp.roundToInt()}dp", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = settings.horizontalMarginDp,
                        onValueChange = { v -> onUpdate { it.copy(horizontalMarginDp = v) } },
                        valueRange = 10f..44f
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Para Gap: ${settings.paragraphSpacingDp.roundToInt()}dp", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = settings.paragraphSpacingDp,
                        onValueChange = { v -> onUpdate { it.copy(paragraphSpacingDp = v) } },
                        valueRange = 4f..28f
                    )
                }
            }

            // Reading Mode
            Text("Layout Mode", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReadingMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.readingMode == mode,
                        onClick = { onUpdate { it.copy(readingMode = mode) } },
                        label = { Text(mode.label) }
                    )
                }
            }

            // Page Animation
            if (settings.readingMode != ReadingMode.CONTINUOUS_SCROLL) {
                Text("Page Turn Effect", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PageTurnAnimation.entries) { anim ->
                        FilterChip(
                            selected = settings.pageTurnAnimation == anim,
                            onClick = { onUpdate { it.copy(pageTurnAnimation = anim) } },
                            label = { Text(anim.label) }
                        )
                    }
                }
            }

            // Alignment & Assist toggles
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextAlignOption.entries.forEach { align ->
                    FilterChip(
                        selected = settings.textAlign == align,
                        onClick = { onUpdate { it.copy(textAlign = align) } },
                        label = { Text("Align: ${align.label}") }
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Bionic Reading Assist", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text("Bold initial word stems for faster scanning", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = settings.bionicReading,
                    onCheckedChange = { v -> onUpdate { it.copy(bionicReading = v) } }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("First-Line Paragraph Indent", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = settings.firstLineIndent,
                    onCheckedChange = { v -> onUpdate { it.copy(firstLineIndent = v) } }
                )
            }

            // Eye Care: Blue Light Filter & Software Dimmer
            HorizontalDivider()
            Text("Eye Comfort & Dimming", style = MaterialTheme.typography.labelLarge)
            Column {
                Text("Blue-Light Warmth Filter: ${(settings.blueLightFilterIntensity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = settings.blueLightFilterIntensity,
                    onValueChange = { v -> onUpdate { it.copy(blueLightFilterIntensity = v) } },
                    valueRange = 0f..0.65f
                )
            }
            Column {
                Text("Extra Night Dimmer: ${(settings.softwareDimming * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = settings.softwareDimming,
                    onValueChange = { v -> onUpdate { it.copy(softwareDimming = v) } },
                    valueRange = 0f..0.7f
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContentsAndNotesSheet(
    toc: List<TocItem>,
    currentChapterIndex: Int,
    bookmarks: List<BookmarkEntity>,
    highlights: List<HighlightEntity>,
    onSelectToc: (TocItem) -> Unit,
    onSelectBookmark: (BookmarkEntity) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onSelectHighlight: (HighlightEntity) -> Unit,
    onDeleteHighlight: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(480.dp)
                .padding(bottom = 16.dp)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Contents (${toc.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Bookmarks (${bookmarks.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Highlights (${highlights.size})") })
            }

            when (selectedTab) {
                0 -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(toc) { item ->
                        val active = item.chapterIndex == currentChapterIndex
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectToc(item)
                                    onDismiss()
                                }
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(
                                    start = (12 + item.depth * 14).dp,
                                    end = 12.dp,
                                    top = 10.dp,
                                    bottom = 10.dp
                                )
                            )
                        }
                    }
                }
                1 -> if (bookmarks.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("No bookmarks yet. Tap the bookmark icon in the reader toolbar.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(bookmarks, key = { it.id }) { bm ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectBookmark(bm)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bm.label, style = MaterialTheme.typography.titleMedium)
                                        if (bm.excerpt.isNotBlank()) {
                                            Text(
                                                text = bm.excerpt,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete bookmark")
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> if (highlights.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("Tap any paragraph while reading to highlight or add a note.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(highlights, key = { it.id }) { hl ->
                            val color = runCatching { HighlightColor.valueOf(hl.colorName) }.getOrDefault(HighlightColor.SOLAR_YELLOW)
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectHighlight(hl)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(44.dp)
                                            .background(color.composeColor, RoundedCornerShape(2.dp))
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(hl.chapterTitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                                        Text(hl.selectedText, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                        if (hl.note.isNotBlank()) {
                                            Text("Note: ${hl.note}", style = MaterialTheme.typography.labelMedium, fontStyle = FontStyle.Italic)
                                        }
                                    }
                                    IconButton(onClick = { onDeleteHighlight(hl.id) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete highlight")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InBookSearchSheet(
    query: String,
    results: List<SearchMatch>,
    onQueryChange: (String) -> Unit,
    onSelectMatch: (SearchMatch) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(480.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search inside this book...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (query.length < 2) "Enter at least 2 characters" else "${results.size} matches found",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(results) { match ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectMatch(match)
                                onDismiss()
                            }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(match.chapterTitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.height(2.dp))
                            Text(match.snippet, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParagraphActionSheet(
    paragraphText: String,
    lookupWord: (String) -> DictionaryEntry?,
    onSaveWordToVocab: (DictionaryEntry, String) -> Unit,
    onSaveHighlight: (HighlightColor, HighlightStyle, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedColor by remember { mutableStateOf(HighlightColor.SOLAR_YELLOW) }
    var selectedStyle by remember { mutableStateOf(HighlightStyle.BACKGROUND) }
    var noteText by remember { mutableStateOf("") }

    val wordsInParagraph = remember(paragraphText) {
        paragraphText.split(Regex("\\s+"))
            .map { it.trim(',', '.', ';', ':', '"', '\'', '!', '?', '—', '(', ')') }
            .filter { it.length >= 4 }
            .distinct()
            .take(18)
    }
    var selectedDictEntry by remember(paragraphText) {
        mutableStateOf(wordsInParagraph.firstNotNullOfOrNull { lookupWord(it) })
    }
    var customWordQuery by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text("Annotate & Lookup", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "“${paragraphText.take(160)}${if (paragraphText.length > 160) "…" else ""}”",
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Highlight Colors
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HighlightColor.entries.forEach { color ->
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(color.composeColor)
                            .border(
                                width = if (selectedColor == color) 3.dp else 1.dp,
                                color = if (selectedColor == color) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable { selectedColor = color }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HighlightStyle.entries.forEach { st ->
                    FilterChip(
                        selected = selectedStyle == st,
                        onClick = { selectedStyle = st },
                        label = { Text(st.label) }
                    )
                }
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Add marginalia note (optional)") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    onSaveHighlight(selectedColor, selectedStyle, noteText)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Highlight")
            }

            HorizontalDivider()
            Text("Offline Word Lookup", style = MaterialTheme.typography.titleMedium)

            OutlinedTextField(
                value = customWordQuery,
                onValueChange = { q ->
                    customWordQuery = q
                    lookupWord(q)?.let { selectedDictEntry = it }
                },
                placeholder = { Text("Type a word to look up...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(wordsInParagraph) { w ->
                    val entry = lookupWord(w)
                    FilterChip(
                        selected = selectedDictEntry?.word.equals(entry?.word ?: w, ignoreCase = true),
                        onClick = {
                            customWordQuery = w
                            selectedDictEntry = entry
                        },
                        label = { Text(w) }
                    )
                }
            }

            selectedDictEntry?.let { entry ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Text(entry.word.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("${entry.phonetic} • ${entry.partOfSpeech}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                            }
                            TextButton(onClick = { onSaveWordToVocab(entry, paragraphText) }) {
                                Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Flashcard")
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(entry.definition, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun TtsMiniPlayerBar(
    ttsState: TtsUiState,
    onPlayPause: () -> Unit,
    onPrevSentence: () -> Unit,
    onNextSentence: () -> Unit,
    onRateChange: (Float) -> Unit,
    onSleepTimer: (Int?) -> Unit,
    onRetryEngine: () -> Unit,
    onOpenTtsSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Offline Read Aloud",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                ttsState.isUnavailable -> "No TTS engine active"
                                ttsState.errorMessage != null -> ttsState.errorMessage
                                ttsState.totalSentences == 0 -> "No readable text in this section"
                                ttsState.isInitializing -> "Starting speech engine…"
                                else -> "Sentence ${ttsState.currentSentenceIndex + 1} / ${ttsState.totalSentences}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = if (ttsState.isUnavailable || ttsState.errorMessage != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrevSentence, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Previous sentence")
                    }
                    IconButton(onClick = onPlayPause, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = if (ttsState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play or pause TTS"
                        )
                    }
                    IconButton(onClick = onNextSentence, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next sentence")
                    }
                    IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close TTS")
                    }
                }
            }
            if (ttsState.isUnavailable) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                ) {
                    OutlinedButton(
                        onClick = onRetryEngine,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).height(36.dp)
                    ) {
                        Text("Retry Audio", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onOpenTtsSettings,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).height(36.dp)
                    ) {
                        Text("TTS Settings", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Speed ${String.format(Locale.US, "%.1fx", ttsState.speechRate)}", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = ttsState.speechRate,
                    onValueChange = onRateChange,
                    valueRange = 0.6f..2.2f,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        val nextTimer = when (ttsState.sleepTimerRemainingMinutes) {
                            null -> 15
                            15 -> 30
                            30 -> 60
                            else -> null
                        }
                        onSleepTimer(nextTimer)
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(Icons.Default.Bedtime, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = ttsState.sleepTimerRemainingMinutes?.let { "${it}m" } ?: "Timer",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
fun RsvpSpeedReaderOverlay(
    text: String,
    onDismiss: () -> Unit
) {
    val words = remember(text) {
        text.split(Regex("\\s+")).filter { it.isNotBlank() }
    }
    var index by remember { mutableIntStateOf(0) }
    var wpm by remember { mutableIntStateOf(320) }
    var isPlaying by remember { mutableStateOf(true) }

    LaunchedEffect(isPlaying, wpm, words) {
        while (isPlaying && words.isNotEmpty() && index < words.size - 1) {
            val baseDelay = (60_000L / wpm.coerceAtLeast(100))
            val currentWord = words[index]
            val punctuationFactor = if (currentWord.endsWith(".") || currentWord.endsWith("!") || currentWord.endsWith("?")) 1.8 else 1.0
            delay((baseDelay * punctuationFactor).toLong())
            index++
        }
        if (index >= words.size - 1) isPlaying = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color(0xFF0E131F),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("RSVP Speed Reader", style = MaterialTheme.typography.titleMedium, color = Color(0xFFE8B86D))
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close speed reader", tint = Color.White)
                    }
                }

                Spacer(Modifier.height(24.dp))

                // Optimal Recognition Point Focal Word
                val word = words.getOrNull(index) ?: "Done"
                val orpIdx = (word.length / 3).coerceIn(0, (word.length - 1).coerceAtLeast(0))
                val annotatedWord = buildAnnotatedString {
                    if (word.isNotEmpty()) {
                        append(word.substring(0, orpIdx))
                        withStyle(SpanStyle(color = Color(0xFFFF6B6B), fontWeight = FontWeight.ExtraBold)) {
                            append(word[orpIdx])
                        }
                        if (orpIdx + 1 < word.length) append(word.substring(orpIdx + 1))
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF161D2E))
                ) {
                    Text(
                        text = annotatedWord,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFFBF7EE)
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Word ${index + 1} of ${words.size.coerceAtLeast(1)} • $wpm WPM",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF9AA3B5)
                )

                Slider(
                    value = wpm.toFloat(),
                    onValueChange = { wpm = it.roundToInt() },
                    valueRange = 180f..750f
                )

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    IconButton(onClick = { index = (index - 15).coerceAtLeast(0) }) {
                        Icon(Icons.Default.FastRewind, contentDescription = "Back 15 words", tint = Color.White)
                    }
                    Button(onClick = {
                        if (index >= words.size - 1) index = 0
                        isPlaying = !isPlaying
                    }) {
                        Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isPlaying) "Pause" else "Start")
                    }
                    IconButton(onClick = { index = (index + 15).coerceAtMost((words.size - 1).coerceAtLeast(0)) }) {
                        Icon(Icons.Default.FastForward, contentDescription = "Forward 15 words", tint = Color.White)
                    }
                }
            }
        }
    }
}
