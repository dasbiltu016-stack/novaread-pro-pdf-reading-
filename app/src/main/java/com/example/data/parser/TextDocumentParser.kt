package com.example.data.parser

import com.example.data.model.BookChapter
import com.example.data.model.BookFormat
import com.example.data.model.InlineSpan
import com.example.data.model.InlineSpanType
import com.example.data.model.ParsedBook
import com.example.data.model.TextBlock
import com.example.data.model.TocItem
import java.io.File
import java.nio.charset.Charset

object TextDocumentParser {

    private val chapterHeadingRegex = Regex(
        """^(chapter|part|book|prologue|epilogue|section|act)\s+([0-9ivxlc]+|[a-z]+)?[:.\-\s]?.*$""",
        RegexOption.IGNORE_CASE
    )

    fun parse(file: File, format: BookFormat, fallbackTitle: String): ParsedBook {
        val rawText = readSmartText(file)
        return when (format) {
            BookFormat.MD -> parseMarkdown(rawText, fallbackTitle)
            BookFormat.HTML -> parseHtml(rawText, fallbackTitle)
            else -> parsePlainText(rawText, fallbackTitle)
        }
    }

    private fun readSmartText(file: File): String {
        val bytes = file.readBytes()
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val utf8 = String(bytes, Charsets.UTF_8)
        return if (utf8.contains('\uFFFD')) {
            String(bytes, Charset.forName("ISO-8859-1"))
        } else utf8
    }

    private fun parseHtml(html: String, fallbackTitle: String): ParsedBook {
        val titleMatch = Regex("""<title[^>]*>(.*?)</title>""", RegexOption.IGNORE_CASE).find(html)
        val title = titleMatch?.groupValues?.get(1)?.let { EpubParser.stripHtmlTags(it) }
            ?.takeIf { it.isNotBlank() } ?: fallbackTitle
        val blocks = HtmlBlockParser.parseHtmlToBlocks(html)
        val chapters = splitBlocksIntoChapters(blocks, title)
        return ParsedBook(
            title = title,
            author = "Local Document",
            description = "",
            chapters = chapters,
            toc = chapters.map { TocItem(it.title, it.index) },
            totalWords = chapters.sumOf { it.wordCount }
        )
    }

    private fun parseMarkdown(md: String, fallbackTitle: String): ParsedBook {
        val lines = md.replace("\r\n", "\n").lines()
        val chapters = mutableListOf<BookChapter>()
        var currentTitle = fallbackTitle
        var currentBlocks = mutableListOf<TextBlock>()
        var blockIdx = 0
        var inCodeBlock = false
        val codeBuffer = StringBuilder()
        val paraBuffer = StringBuilder()
        var detectedDocTitle = fallbackTitle

        fun flushParagraph() {
            val raw = paraBuffer.toString().trim()
            paraBuffer.clear()
            if (raw.isEmpty()) return
            val (text, spans) = parseMarkdownInline(raw)
            currentBlocks += TextBlock.Paragraph(text, blockIdx++, spans = spans)
        }

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.startsWith("```")) {
                flushParagraph()
                if (inCodeBlock) {
                    currentBlocks += TextBlock.Paragraph(codeBuffer.toString().trimEnd(), blockIdx++, isCode = true)
                    codeBuffer.clear()
                    inCodeBlock = false
                } else {
                    inCodeBlock = true
                }
                continue
            }
            if (inCodeBlock) {
                codeBuffer.appendLine(line)
                continue
            }
            if (trimmed == "---" || trimmed == "***") {
                flushParagraph()
                currentBlocks += TextBlock.Divider(blockIdx++)
                continue
            }
            if (trimmed.startsWith("#")) {
                flushParagraph()
                val level = trimmed.takeWhile { it == '#' }.length.coerceIn(1, 6)
                val headingText = trimmed.drop(level).trim()
                if (level == 1 && detectedDocTitle == fallbackTitle && headingText.isNotEmpty()) {
                    detectedDocTitle = headingText
                }
                if (level <= 2 && currentBlocks.isNotEmpty()) {
                    chapters += makeChapter(chapters.size, currentTitle, currentBlocks)
                    currentBlocks = mutableListOf()
                    blockIdx = 0
                }
                if (level <= 2) currentTitle = headingText.ifEmpty { "Section ${chapters.size + 1}" }
                currentBlocks += TextBlock.Heading(level, headingText, blockIdx++)
                continue
            }
            if (trimmed.startsWith(">")) {
                flushParagraph()
                val quoteText = trimmed.removePrefix(">").trim()
                if (quoteText.isNotEmpty()) {
                    val (t, s) = parseMarkdownInline(quoteText)
                    currentBlocks += TextBlock.Paragraph(t, blockIdx++, isQuote = true, spans = s)
                }
                continue
            }
            if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
                flushParagraph()
                val (t, s) = parseMarkdownInline("• " + trimmed.drop(2).trim())
                currentBlocks += TextBlock.Paragraph(t, blockIdx++, spans = s)
                continue
            }
            if (trimmed.isEmpty()) {
                flushParagraph()
            } else {
                if (paraBuffer.isNotEmpty()) paraBuffer.append(' ')
                paraBuffer.append(trimmed)
            }
        }
        flushParagraph()
        if (currentBlocks.isNotEmpty() || chapters.isEmpty()) {
            chapters += makeChapter(chapters.size, currentTitle, currentBlocks)
        }

        return ParsedBook(
            title = detectedDocTitle,
            author = "Markdown Document",
            description = "",
            chapters = chapters,
            toc = chapters.map { TocItem(it.title, it.index) },
            totalWords = chapters.sumOf { it.wordCount }
        )
    }

    private fun parseMarkdownInline(raw: String): Pair<String, List<InlineSpan>> {
        val out = StringBuilder()
        val spans = mutableListOf<InlineSpan>()
        val tokenRegex = Regex("""(\*\*[^*]+\*\*|\*[^*]+\*|`[^`]+`)""")
        var idx = 0
        for (match in tokenRegex.findAll(raw)) {
            if (match.range.first > idx) out.append(raw.substring(idx, match.range.first))
            val token = match.value
            val start = out.length
            when {
                token.startsWith("**") -> {
                    out.append(token.removeSurrounding("**"))
                    spans += InlineSpan(start, out.length, InlineSpanType.BOLD)
                }
                token.startsWith("*") -> {
                    out.append(token.removeSurrounding("*"))
                    spans += InlineSpan(start, out.length, InlineSpanType.ITALIC)
                }
                token.startsWith("`") -> {
                    out.append(token.removeSurrounding("`"))
                    spans += InlineSpan(start, out.length, InlineSpanType.CODE)
                }
            }
            idx = match.range.last + 1
        }
        if (idx < raw.length) out.append(raw.substring(idx))
        return out.toString() to spans
    }

    private fun parsePlainText(raw: String, fallbackTitle: String): ParsedBook {
        val normalized = raw.replace("\r\n", "\n")
        val paragraphs = normalized.split(Regex("\n{2,}"))
            .map { it.replace('\n', ' ').replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }

        val chapters = mutableListOf<BookChapter>()
        var currentTitle = "Beginning"
        var currentBlocks = mutableListOf<TextBlock>()
        var blockIdx = 0
        var wordBucket = 0

        for (para in paragraphs) {
            val isHeading = para.length < 90 && chapterHeadingRegex.matches(para)
            if (isHeading && currentBlocks.isNotEmpty()) {
                chapters += makeChapter(chapters.size, currentTitle, currentBlocks)
                currentBlocks = mutableListOf()
                blockIdx = 0
                wordBucket = 0
            }
            if (isHeading) {
                currentTitle = para
                currentBlocks += TextBlock.Heading(2, para, blockIdx++)
            } else {
                currentBlocks += TextBlock.Paragraph(para, blockIdx++)
                wordBucket += EpubParser.countWords(para)
                if (wordBucket >= 2200) {
                    chapters += makeChapter(chapters.size, currentTitle, currentBlocks)
                    currentBlocks = mutableListOf()
                    blockIdx = 0
                    wordBucket = 0
                    currentTitle = "Part ${chapters.size + 1}"
                }
            }
        }
        if (currentBlocks.isNotEmpty() || chapters.isEmpty()) {
            chapters += makeChapter(chapters.size, currentTitle, currentBlocks)
        }

        return ParsedBook(
            title = fallbackTitle,
            author = "Text Document",
            description = "",
            chapters = chapters,
            toc = chapters.map { TocItem(it.title, it.index) },
            totalWords = chapters.sumOf { it.wordCount }
        )
    }

    private fun splitBlocksIntoChapters(blocks: List<TextBlock>, fallbackTitle: String): List<BookChapter> {
        val chapters = mutableListOf<BookChapter>()
        var currentTitle = fallbackTitle
        var current = mutableListOf<TextBlock>()
        var blockIdx = 0

        for (b in blocks) {
            if (b is TextBlock.Heading && b.level <= 2 && current.isNotEmpty()) {
                chapters += makeChapter(chapters.size, currentTitle, current)
                current = mutableListOf()
                blockIdx = 0
            }
            if (b is TextBlock.Heading && b.level <= 2) currentTitle = b.text
            current += when (b) {
                is TextBlock.Heading -> b.copy(blockIndex = blockIdx++)
                is TextBlock.Paragraph -> b.copy(blockIndex = blockIdx++)
                is TextBlock.ImageBlock -> b.copy(blockIndex = blockIdx++)
                is TextBlock.Divider -> b.copy(blockIndex = blockIdx++)
            }
        }
        if (current.isNotEmpty() || chapters.isEmpty()) {
            chapters += makeChapter(chapters.size, currentTitle, current)
        }
        return chapters
    }

    private fun makeChapter(index: Int, title: String, blocks: List<TextBlock>): BookChapter {
        val plain = blocks.joinToString("\n\n") {
            when (it) {
                is TextBlock.Heading -> it.text
                is TextBlock.Paragraph -> it.text
                is TextBlock.ImageBlock -> it.caption
                is TextBlock.Divider -> ""
            }
        }.trim()
        return BookChapter(
            index = index,
            title = title,
            blocks = blocks,
            plainText = plain,
            wordCount = EpubParser.countWords(plain)
        )
    }
}
