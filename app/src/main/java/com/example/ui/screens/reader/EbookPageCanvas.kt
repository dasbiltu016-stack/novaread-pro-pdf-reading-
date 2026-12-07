package com.example.ui.screens.reader

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.HighlightEntity
import com.example.data.model.BookChapter
import com.example.data.model.HighlightColor
import com.example.data.model.HighlightStyle
import com.example.data.model.InlineSpanType
import com.example.data.model.PageTurnAnimation
import com.example.data.model.ReaderSettings
import com.example.data.model.ReaderThemes
import com.example.data.model.ReadingMode
import com.example.data.model.TapAction
import com.example.data.model.TextAlignOption
import com.example.data.model.TextBlock
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.toComposeFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.absoluteValue

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EbookReaderCanvas(
    chapter: BookChapter,
    totalChapters: Int,
    initialPage: Int,
    settings: ReaderSettings,
    highlights: List<HighlightEntity>,
    isAutoScrolling: Boolean,
    onPageChanged: (pageIndex: Int, totalPages: Int) -> Unit,
    onRequestNextChapter: () -> Unit,
    onRequestPrevChapter: () -> Unit,
    onTapAction: (TapAction) -> Unit,
    onBlockTapped: (blockIndex: Int, text: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = ReaderThemes.byId(settings.themeId)
    val bgColor = if (settings.useCustomColors) Color(settings.customBgHex) else theme.backgroundColor
    val textColor = if (settings.useCustomColors) Color(settings.customTextHex) else theme.textColor
    val accentColor = theme.accentColor
    val secondaryColor = theme.secondaryTextColor
    val fontFamily = settings.fontFamily.toComposeFontFamily()
    val chapterHighlights = remember(highlights, chapter.index) {
        highlights.filter { it.chapterIndex == chapter.index }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        val useDualColumn = settings.readingMode == ReadingMode.DUAL_PAGE && maxWidth >= 560.dp

        if (settings.readingMode == ReadingMode.CONTINUOUS_SCROLL) {
            val listState = rememberLazyListState()

            LaunchedEffect(isAutoScrolling, settings.autoScrollSpeed) {
                while (isAutoScrolling) {
                    val pxPerFrame = (settings.autoScrollSpeed / 30f).coerceAtLeast(0.8f)
                    val consumed = listState.scrollBy(pxPerFrame)
                    if (consumed == 0f) {
                        delay(350)
                        if (chapter.index + 1 < totalChapters) {
                            onRequestNextChapter()
                        }
                        break
                    }
                    delay(16L)
                }
            }

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    horizontal = settings.horizontalMarginDp.dp,
                    vertical = settings.verticalMarginDp.dp + 12.dp
                ),
                verticalArrangement = Arrangement.spacedBy(settings.paragraphSpacingDp.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(settings.tapCenterAction) {
                        detectTapGestures { onTapAction(settings.tapCenterAction) }
                    }
            ) {
                items(chapter.blocks, key = { "${chapter.index}_${it.blockIndex}" }) { block ->
                    RenderTextBlock(
                        block = block,
                        settings = settings,
                        fontFamily = fontFamily,
                        textColor = textColor,
                        accentColor = accentColor,
                        secondaryColor = secondaryColor,
                        highlights = chapterHighlights,
                        onBlockClick = { idx, txt -> onBlockTapped(idx, txt) }
                    )
                }
                item {
                    Spacer(Modifier.height(48.dp))
                }
            }
        } else {
            // Paginate blocks cleanly to viewport capacity
            val availableHeightDp = (maxHeight.value - settings.verticalMarginDp * 2f - 48f).coerceAtLeast(220f)
            val availableWidthDp = ((if (useDualColumn) maxWidth.value / 2f else maxWidth.value) - settings.horizontalMarginDp * 2f).coerceAtLeast(180f)

            val pages = remember(
                chapter.index,
                chapter.blocks,
                settings.fontSizeSp,
                settings.lineHeightMultiplier,
                settings.paragraphSpacingDp,
                availableHeightDp,
                availableWidthDp
            ) {
                paginateBlocks(
                    blocks = chapter.blocks,
                    fontSizeSp = settings.fontSizeSp,
                    lineHeightMult = settings.lineHeightMultiplier,
                    paraSpacingDp = settings.paragraphSpacingDp,
                    pageWidthDp = availableWidthDp,
                    pageHeightDp = availableHeightDp
                )
            }

            val pageBuckets = remember(pages, useDualColumn) {
                if (useDualColumn) pages.chunked(2) else pages.map { listOf(it) }
            }

            val totalPages = pageBuckets.size.coerceAtLeast(1)
            val safeInitial = initialPage.coerceIn(0, totalPages - 1)
            val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { totalPages })
            val scope = rememberCoroutineScope()

            LaunchedEffect(chapter.index) {
                if (pagerState.currentPage != safeInitial) {
                    pagerState.scrollToPage(safeInitial)
                }
            }

            LaunchedEffect(pagerState.currentPage, totalPages) {
                onPageChanged(pagerState.currentPage, totalPages)
            }

            fun navigatePage(delta: Int) {
                scope.launch {
                    val target = pagerState.currentPage + delta
                    when {
                        target < 0 -> onRequestPrevChapter()
                        target >= totalPages -> onRequestNextChapter()
                        else -> {
                            if (settings.pageTurnAnimation == PageTurnAnimation.NONE) {
                                pagerState.scrollToPage(target)
                            } else {
                                pagerState.animateScrollToPage(target)
                            }
                        }
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(settings.tapLeftAction, settings.tapCenterAction, settings.tapRightAction, totalPages) {
                        detectTapGestures { offset ->
                            val w = size.width.toFloat()
                            val action = when {
                                offset.x < w * 0.28f -> settings.tapLeftAction
                                offset.x > w * 0.72f -> settings.tapRightAction
                                else -> settings.tapCenterAction
                            }
                            when (action) {
                                TapAction.NEXT_PAGE -> navigatePage(1)
                                TapAction.PREV_PAGE -> navigatePage(-1)
                                else -> onTapAction(action)
                            }
                        }
                    }
            ) { pageBucketIdx ->
                val pageOffset = ((pagerState.currentPage - pageBucketIdx) + pagerState.currentPageOffsetFraction)
                val bucket = pageBuckets.getOrNull(pageBucketIdx).orEmpty()

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            when (settings.pageTurnAnimation) {
                                PageTurnAnimation.BOOK_FLIP -> {
                                    cameraDistance = 16f * density
                                    rotationY = (pageOffset * -28f).coerceIn(-45f, 45f)
                                    alpha = 1f - (pageOffset.absoluteValue * 0.25f).coerceIn(0f, 0.5f)
                                }
                                PageTurnAnimation.FADE -> {
                                    alpha = 1f - pageOffset.absoluteValue.coerceIn(0f, 1f)
                                }
                                else -> Unit
                            }
                        }
                        .padding(
                            horizontal = settings.horizontalMarginDp.dp,
                            vertical = settings.verticalMarginDp.dp
                        )
                ) {
                    if (useDualColumn) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(28.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(settings.paragraphSpacingDp.dp),
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            ) {
                                bucket.getOrNull(0).orEmpty().forEach { block ->
                                    RenderTextBlock(
                                        block = block,
                                        settings = settings,
                                        fontFamily = fontFamily,
                                        textColor = textColor,
                                        accentColor = accentColor,
                                        secondaryColor = secondaryColor,
                                        highlights = chapterHighlights,
                                        onBlockClick = onBlockTapped
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(secondaryColor.copy(alpha = 0.2f))
                            )
                            Column(
                                verticalArrangement = Arrangement.spacedBy(settings.paragraphSpacingDp.dp),
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            ) {
                                bucket.getOrNull(1).orEmpty().forEach { block ->
                                    RenderTextBlock(
                                        block = block,
                                        settings = settings,
                                        fontFamily = fontFamily,
                                        textColor = textColor,
                                        accentColor = accentColor,
                                        secondaryColor = secondaryColor,
                                        highlights = chapterHighlights,
                                        onBlockClick = onBlockTapped
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(settings.paragraphSpacingDp.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            bucket.firstOrNull().orEmpty().forEach { block ->
                                RenderTextBlock(
                                    block = block,
                                    settings = settings,
                                    fontFamily = fontFamily,
                                    textColor = textColor,
                                    accentColor = accentColor,
                                    secondaryColor = secondaryColor,
                                    highlights = chapterHighlights,
                                    onBlockClick = onBlockTapped
                                )
                            }
                        }
                    }

                    // Bottom running footer (chapter + page)
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        Text(
                            text = chapter.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryColor.copy(alpha = 0.75f),
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${pageBucketIdx + 1} / $totalPages",
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryColor.copy(alpha = 0.75f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderTextBlock(
    block: TextBlock,
    settings: ReaderSettings,
    fontFamily: FontFamily,
    textColor: Color,
    accentColor: Color,
    secondaryColor: Color,
    highlights: List<HighlightEntity>,
    onBlockClick: (Int, String) -> Unit
) {
    when (block) {
        is TextBlock.Heading -> {
            val sizeSp = when (block.level) {
                1 -> (settings.fontSizeSp * 1.55f).coerceAtMost(42f)
                2 -> (settings.fontSizeSp * 1.3f).coerceAtMost(34f)
                else -> (settings.fontSizeSp * 1.15f).coerceAtMost(28f)
            }
            Text(
                text = block.text,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = sizeSp.sp,
                lineHeight = (sizeSp * 1.28f).sp,
                color = textColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp)
                    .clickable { onBlockClick(block.blockIndex, block.text) }
            )
        }
        is TextBlock.Paragraph -> {
            val blockHighlights = highlights.filter { it.blockIndex == block.blockIndex }
            val annotated = remember(block, settings.bionicReading, settings.firstLineIndent, blockHighlights) {
                buildStyledParagraph(
                    block = block,
                    bionic = settings.bionicReading,
                    firstLineIndent = settings.firstLineIndent && !block.isQuote && !block.isCode,
                    highlights = blockHighlights,
                    accentColor = accentColor
                )
            }
            val align = if (settings.textAlign == TextAlignOption.JUSTIFY && !block.isCode) {
                TextAlign.Justify
            } else TextAlign.Start

            if (block.isQuote) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.08f))
                        .clickable { onBlockClick(block.blockIndex, block.text) }
                        .padding(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(24.dp)
                            .background(accentColor)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = annotated,
                        fontFamily = fontFamily,
                        fontStyle = FontStyle.Italic,
                        fontSize = settings.fontSizeSp.sp,
                        lineHeight = (settings.fontSizeSp * settings.lineHeightMultiplier).sp,
                        letterSpacing = settings.letterSpacingEm.em,
                        color = textColor.copy(alpha = 0.92f),
                        modifier = Modifier.weight(1f)
                    )
                }
            } else if (block.isCode) {
                Text(
                    text = block.text,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = (settings.fontSizeSp * 0.85f).sp,
                    lineHeight = (settings.fontSizeSp * 1.25f).sp,
                    color = textColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(secondaryColor.copy(alpha = 0.12f))
                        .clickable { onBlockClick(block.blockIndex, block.text) }
                        .padding(12.dp)
                )
            } else {
                Text(
                    text = annotated,
                    fontFamily = fontFamily,
                    fontSize = settings.fontSizeSp.sp,
                    lineHeight = (settings.fontSizeSp * settings.lineHeightMultiplier).sp,
                    letterSpacing = settings.letterSpacingEm.em,
                    textAlign = align,
                    color = textColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onBlockClick(block.blockIndex, block.text) }
                )
            }
        }
        is TextBlock.ImageBlock -> {
            val file = File(block.imagePath)
            if (file.exists()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                ) {
                    AsyncImage(
                        model = file,
                        contentDescription = block.caption.ifEmpty { "Book illustration" },
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    if (block.caption.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = block.caption,
                            style = MaterialTheme.typography.labelMedium,
                            color = secondaryColor
                        )
                    }
                }
            }
        }
        is TextBlock.Divider -> {
            HorizontalDivider(
                color = secondaryColor.copy(alpha = 0.25f),
                thickness = 1.dp,
                modifier = Modifier.padding(vertical = 10.dp, horizontal = 36.dp)
            )
        }
    }
}

private fun buildStyledParagraph(
    block: TextBlock.Paragraph,
    bionic: Boolean,
    firstLineIndent: Boolean,
    highlights: List<HighlightEntity>,
    accentColor: Color
): AnnotatedString {
    val prefix = if (firstLineIndent) "\u2003\u2003" else ""
    val raw = prefix + block.text
    return buildAnnotatedString {
        append(raw)

        // Inline spans from EPUB/Markdown
        val shift = prefix.length
        block.spans.forEach { span ->
            val s = (span.start + shift).coerceIn(0, raw.length)
            val e = (span.end + shift).coerceIn(s, raw.length)
            if (e > s) {
                val style = when (span.type) {
                    InlineSpanType.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
                    InlineSpanType.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
                    InlineSpanType.UNDERLINE -> SpanStyle(textDecoration = TextDecoration.Underline)
                    InlineSpanType.CODE -> SpanStyle(fontFamily = JetBrainsMonoFamily, background = accentColor.copy(alpha = 0.14f))
                }
                addStyle(style, s, e)
            }
        }

        // Bionic reading bold stems
        if (bionic) {
            val wordRegex = Regex("\\b[\\p{L}]{2,}\\b")
            for (match in wordRegex.findAll(raw)) {
                val len = match.value.length
                val boldLen = when {
                    len <= 3 -> 1
                    len <= 6 -> 2
                    else -> (len * 0.45f).toInt().coerceAtLeast(3)
                }
                addStyle(
                    SpanStyle(fontWeight = FontWeight.ExtraBold),
                    match.range.first,
                    (match.range.first + boldLen).coerceAtMost(raw.length)
                )
            }
        }

        // User Highlights
        highlights.forEach { hl ->
            val hlColor = runCatching { HighlightColor.valueOf(hl.colorName) }
                .getOrDefault(HighlightColor.SOLAR_YELLOW)
            val styleType = runCatching { HighlightStyle.valueOf(hl.styleName) }
                .getOrDefault(HighlightStyle.BACKGROUND)
            val spanStyle = when (styleType) {
                HighlightStyle.BACKGROUND -> SpanStyle(background = Color(hlColor.argbHex))
                HighlightStyle.UNDERLINE -> SpanStyle(textDecoration = TextDecoration.Underline, color = hlColor.composeColor)
                HighlightStyle.SQUIGGLE -> SpanStyle(textDecoration = TextDecoration.Underline, background = hlColor.composeColor.copy(alpha = 0.2f))
                HighlightStyle.STRIKETHROUGH -> SpanStyle(textDecoration = TextDecoration.LineThrough)
            }
            addStyle(spanStyle, shift, raw.length)
        }
    }
}

private fun paginateBlocks(
    blocks: List<TextBlock>,
    fontSizeSp: Float,
    lineHeightMult: Float,
    paraSpacingDp: Float,
    pageWidthDp: Float,
    pageHeightDp: Float
): List<List<TextBlock>> {
    if (blocks.isEmpty()) return listOf(emptyList())

    val charsPerLine = ((pageWidthDp / (fontSizeSp * 0.54f)).toInt()).coerceAtLeast(22)
    val lineHeightDp = fontSizeSp * lineHeightMult
    val pages = mutableListOf<List<TextBlock>>()
    var currentPage = mutableListOf<TextBlock>()
    var usedHeight = 0f

    fun estimateHeight(b: TextBlock): Float = when (b) {
        is TextBlock.Heading -> {
            val lines = ((b.text.length / (charsPerLine * 0.72f)).toInt() + 1).coerceAtLeast(1)
            lines * (fontSizeSp * 1.4f * 1.28f) + 18f
        }
        is TextBlock.Paragraph -> {
            val lines = ((b.text.length / charsPerLine) + 1).coerceAtLeast(1)
            lines * lineHeightDp + paraSpacingDp + if (b.isQuote || b.isCode) 24f else 0f
        }
        is TextBlock.ImageBlock -> 236f
        is TextBlock.Divider -> 22f
    }

    for (block in blocks) {
        // Split very long paragraphs so they never overflow a single page!
        if (block is TextBlock.Paragraph && estimateHeight(block) > pageHeightDp * 0.85f && block.text.length > 400) {
            val sentences = block.text.split(Regex("(?<=[.!?])\\s+"))
            val chunkBuilder = StringBuilder()
            for (sentence in sentences) {
                val candidate = if (chunkBuilder.isEmpty()) sentence else "$chunkBuilder $sentence"
                val subBlock = TextBlock.Paragraph(candidate, block.blockIndex, block.isQuote, block.isCode)
                if (usedHeight + estimateHeight(subBlock) > pageHeightDp && currentPage.isNotEmpty()) {
                    if (chunkBuilder.isNotEmpty()) {
                        currentPage += TextBlock.Paragraph(chunkBuilder.toString(), block.blockIndex, block.isQuote, block.isCode)
                        chunkBuilder.clear()
                    }
                    pages += currentPage
                    currentPage = mutableListOf()
                    usedHeight = 0f
                }
                if (chunkBuilder.isNotEmpty()) chunkBuilder.append(' ')
                chunkBuilder.append(sentence)
            }
            if (chunkBuilder.isNotEmpty()) {
                val tail = TextBlock.Paragraph(chunkBuilder.toString(), block.blockIndex, block.isQuote, block.isCode)
                currentPage += tail
                usedHeight += estimateHeight(tail)
            }
            continue
        }

        val h = estimateHeight(block)
        if (usedHeight + h > pageHeightDp && currentPage.isNotEmpty()) {
            pages += currentPage
            currentPage = mutableListOf()
            usedHeight = 0f
        }
        currentPage += block
        usedHeight += h
    }

    if (currentPage.isNotEmpty()) pages += currentPage
    return pages.ifEmpty { listOf(emptyList()) }
}
