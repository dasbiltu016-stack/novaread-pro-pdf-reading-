package com.example.data.parser

import android.util.Base64
import android.util.Xml
import com.example.data.model.BookChapter
import com.example.data.model.ParsedBook
import com.example.data.model.TextBlock
import com.example.data.model.TocItem
import org.xmlpull.v1.XmlPullParser
import java.io.File

object Fb2Parser {

    data class Fb2ExtractResult(
        val parsedBook: ParsedBook,
        val extractedCoverPath: String?
    )

    fun parse(
        fb2File: File,
        coverOutputDir: File? = null,
        bookUniqueKey: String = fb2File.nameWithoutExtension
    ): Fb2ExtractResult {
        var title = fb2File.nameWithoutExtension
        val authors = mutableListOf<String>()
        var description = ""
        var coverBinaryId: String? = null
        val binaries = mutableMapOf<String, String>()
        val chapters = mutableListOf<BookChapter>()

        val rawXml = fb2File.readText(Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        rawXml.reader().use { reader ->
            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                setInput(reader)
            }

            var event = parser.eventType
            var inTitleInfo = false
            var inAuthor = false
            var authorFirst = ""
            var authorLast = ""
            var inAnnotation = false
            var inBody = false
            var inSection = false
            var inSectionTitle = false
            var currentSectionTitle = ""
            var currentBlocks = mutableListOf<TextBlock>()
            var blockIdx = 0
            var binaryId: String? = null

            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name.lowercase()) {
                        "title-info" -> inTitleInfo = true
                        "author" -> if (inTitleInfo) {
                            inAuthor = true; authorFirst = ""; authorLast = ""
                        }
                        "first-name" -> if (inAuthor) authorFirst = safeText(parser)
                        "last-name" -> if (inAuthor) authorLast = safeText(parser)
                        "book-title" -> if (inTitleInfo) {
                            val t = safeText(parser).trim()
                            if (t.isNotEmpty()) title = t
                        }
                        "annotation" -> if (inTitleInfo) inAnnotation = true
                        "coverpage" -> Unit
                        "image" -> {
                            val href = parser.getAttributeValue(null, "l:href")
                                ?: parser.getAttributeValue(null, "xlink:href")
                                ?: parser.getAttributeValue(null, "href")
                            if (inTitleInfo && coverBinaryId == null && !href.isNullOrBlank()) {
                                coverBinaryId = href.trimStart('#')
                            }
                        }
                        "body" -> inBody = true
                        "section" -> if (inBody) {
                            if (inSection && currentBlocks.isNotEmpty()) {
                                chapters += buildChapter(chapters.size, currentSectionTitle, currentBlocks)
                            }
                            inSection = true
                            currentSectionTitle = ""
                            currentBlocks = mutableListOf()
                            blockIdx = 0
                        }
                        "title" -> if (inSection) inSectionTitle = true
                        "p" -> {
                            val text = readMixedElementText(parser, "p").trim()
                            if (text.isNotEmpty()) {
                                when {
                                    inAnnotation -> description = if (description.isEmpty()) text else "$description\n$text"
                                    inSectionTitle -> {
                                        currentSectionTitle = if (currentSectionTitle.isEmpty()) text else "$currentSectionTitle - $text"
                                        currentBlocks += TextBlock.Heading(2, text, blockIdx++)
                                    }
                                    inSection -> currentBlocks += TextBlock.Paragraph(text, blockIdx++)
                                }
                            }
                        }
                        "cite" -> if (inSection) {
                            val text = readMixedElementText(parser, "cite").trim()
                            if (text.isNotEmpty()) {
                                currentBlocks += TextBlock.Paragraph(text, blockIdx++, isQuote = true)
                            }
                        }
                        "empty-line" -> if (inSection) {
                            currentBlocks += TextBlock.Divider(blockIdx++)
                        }
                        "binary" -> {
                            binaryId = parser.getAttributeValue(null, "id")
                            if (!binaryId.isNullOrBlank()) {
                                binaries[binaryId] = safeText(parser)
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> when (parser.name.lowercase()) {
                        "title-info" -> inTitleInfo = false
                        "author" -> if (inAuthor) {
                            val full = "$authorFirst $authorLast".trim()
                            if (full.isNotEmpty()) authors += full
                            inAuthor = false
                        }
                        "annotation" -> inAnnotation = false
                        "title" -> inSectionTitle = false
                        "section" -> if (inSection) {
                            if (currentBlocks.isNotEmpty()) {
                                chapters += buildChapter(chapters.size, currentSectionTitle, currentBlocks)
                                currentBlocks = mutableListOf()
                                currentSectionTitle = ""
                            }
                            inSection = false
                        }
                        "body" -> {
                            if (currentBlocks.isNotEmpty()) {
                                chapters += buildChapter(chapters.size, currentSectionTitle, currentBlocks)
                            }
                            inBody = false
                        }
                    }
                }
                event = parser.next()
            }
        }

        var coverPath: String? = null
        val b64 = coverBinaryId?.let { binaries[it] } ?: binaries.values.firstOrNull()
        if (!b64.isNullOrBlank() && coverOutputDir != null) {
            runCatching {
                val bytes = Base64.decode(b64.replace(Regex("\\s+"), ""), Base64.DEFAULT)
                coverOutputDir.mkdirs()
                val out = File(coverOutputDir, "${bookUniqueKey}_cover.jpg")
                out.writeBytes(bytes)
                coverPath = out.absolutePath
            }
        }

        val finalChapters = chapters.ifEmpty {
            listOf(
                BookChapter(
                    index = 0,
                    title = title,
                    blocks = listOf(TextBlock.Paragraph("Empty FB2 document.", 0)),
                    plainText = "Empty FB2 document.",
                    wordCount = 3
                )
            )
        }

        return Fb2ExtractResult(
            parsedBook = ParsedBook(
                title = title,
                author = authors.joinToString(", ").ifEmpty { "Unknown Author" },
                description = description,
                chapters = finalChapters,
                toc = finalChapters.map { TocItem(it.title, it.index) },
                totalWords = finalChapters.sumOf { it.wordCount }
            ),
            extractedCoverPath = coverPath
        )
    }

    private fun buildChapter(idx: Int, rawTitle: String, blocks: List<TextBlock>): BookChapter {
        val title = rawTitle.ifBlank { "Section ${idx + 1}" }
        val plain = blocks.joinToString("\n\n") {
            when (it) {
                is TextBlock.Heading -> it.text
                is TextBlock.Paragraph -> it.text
                is TextBlock.ImageBlock -> it.caption
                is TextBlock.Divider -> ""
            }
        }.trim()
        return BookChapter(
            index = idx,
            title = title,
            blocks = blocks,
            plainText = plain,
            wordCount = EpubParser.countWords(plain)
        )
    }

    private fun safeText(parser: XmlPullParser): String =
        runCatching { parser.nextText() }.getOrDefault("")

    private fun readMixedElementText(parser: XmlPullParser, stopTag: String): String {
        val sb = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.TEXT -> sb.append(parser.text ?: "")
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals(stopTag, ignoreCase = true) && depth == 1) {
                        depth = 0
                    } else {
                        depth--
                    }
                }
                XmlPullParser.END_DOCUMENT -> break
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ")
    }
}
