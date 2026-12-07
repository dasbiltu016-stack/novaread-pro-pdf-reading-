package com.example.data.parser

import android.util.Xml
import com.example.data.model.BookChapter
import com.example.data.model.InlineSpan
import com.example.data.model.InlineSpanType
import com.example.data.model.ParsedBook
import com.example.data.model.TextBlock
import com.example.data.model.TocItem
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.net.URLDecoder
import java.util.zip.ZipFile

object EpubParser {

    data class EpubExtractResult(
        val parsedBook: ParsedBook,
        val extractedCoverPath: String?
    )

    private data class ManifestItem(
        val id: String,
        val href: String,
        val mediaType: String,
        val properties: String = ""
    )

    fun parse(
        epubFile: File,
        coverOutputDir: File? = null,
        imageCacheDir: File? = null,
        bookUniqueKey: String = epubFile.nameWithoutExtension
    ): EpubExtractResult {
        ZipFile(epubFile).use { zip ->
            val containerEntry = zip.getEntry("META-INF/container.xml")
            val opfPath = if (containerEntry != null) {
                zip.getInputStream(containerEntry).use { parseContainerXml(it) }
            } else {
                zip.entries().asSequence()
                    .firstOrNull { it.name.endsWith(".opf", ignoreCase = true) }?.name
            } ?: throw IllegalArgumentException("Invalid EPUB: missing OPF package")

            val opfDir = opfPath.substringBeforeLast('/', "")
            val opfEntry = zip.getEntry(opfPath)
                ?: throw IllegalArgumentException("Invalid EPUB: OPF not found at $opfPath")

            var title = epubFile.nameWithoutExtension
            var author = "Unknown Author"
            var description = ""
            var coverMetaId: String? = null
            var ncxId: String? = null
            val manifest = linkedMapOf<String, ManifestItem>()
            val spineIds = mutableListOf<String>()

            zip.getInputStream(opfEntry).use { stream ->
                val parser = createSafeXmlParser(stream, processNamespaces = true)
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG) {
                        when (parser.name.lowercase()) {
                            "title" -> {
                                val text = safeNextText(parser).trim()
                                if (text.isNotEmpty()) title = text
                            }
                            "creator" -> {
                                val text = safeNextText(parser).trim()
                                if (text.isNotEmpty()) author = text
                            }
                            "description" -> {
                                val text = safeNextText(parser).trim()
                                if (text.isNotEmpty()) description = stripHtmlTags(text)
                            }
                            "meta" -> {
                                val nameAttr = parser.getAttributeValue(null, "name")
                                val contentAttr = parser.getAttributeValue(null, "content")
                                if (nameAttr.equals("cover", ignoreCase = true) && !contentAttr.isNullOrBlank()) {
                                    coverMetaId = contentAttr
                                }
                            }
                            "item" -> {
                                val id = parser.getAttributeValue(null, "id") ?: ""
                                val href = parser.getAttributeValue(null, "href") ?: ""
                                val mediaType = parser.getAttributeValue(null, "media-type") ?: ""
                                val props = parser.getAttributeValue(null, "properties") ?: ""
                                if (id.isNotEmpty() && href.isNotEmpty()) {
                                    manifest[id] = ManifestItem(id, decodeHref(href), mediaType, props)
                                }
                            }
                            "spine" -> {
                                ncxId = parser.getAttributeValue(null, "toc")
                            }
                            "itemref" -> {
                                val idref = parser.getAttributeValue(null, "idref")
                                if (!idref.isNullOrBlank()) spineIds.add(idref)
                            }
                        }
                    }
                    event = parser.next()
                }
            }

            // Extract cover image if available
            val coverItem = manifest.values.firstOrNull { "cover-image" in it.properties }
                ?: coverMetaId?.let { manifest[it] }
                ?: manifest.values.firstOrNull {
                    it.mediaType.startsWith("image/") &&
                        (it.id.contains("cover", true) || it.href.contains("cover", true))
                }

            var savedCoverPath: String? = null
            if (coverItem != null && coverOutputDir != null) {
                val zipPath = resolveZipPath(opfDir, coverItem.href)
                val entry = findZipEntryIgnoreCase(zip, zipPath)
                if (entry != null) {
                    coverOutputDir.mkdirs()
                    val ext = coverItem.href.substringAfterLast('.', "jpg")
                    val outFile = File(coverOutputDir, "${bookUniqueKey}_cover.$ext")
                    zip.getInputStream(entry).use { input ->
                        outFile.outputStream().use { output -> input.copyTo(output) }
                    }
                    savedCoverPath = outFile.absolutePath
                }
            }

            // Build spine href -> chapterIndex map
            val spineItems = spineIds.mapNotNull { manifest[it] }
                .ifEmpty {
                    manifest.values.filter {
                        it.mediaType.contains("html", true) || it.mediaType.contains("xhtml", true)
                    }
                }

            val hrefToChapterIndex = mutableMapOf<String, Int>()
            spineItems.forEachIndexed { idx, item ->
                val resolved = resolveZipPath(opfDir, item.href)
                hrefToChapterIndex[resolved] = idx
                hrefToChapterIndex[item.href] = idx
                hrefToChapterIndex[item.href.substringAfterLast('/')] = idx
            }

            // Parse TOC (NCX or EPUB3 Nav)
            val tocItems = mutableListOf<TocItem>()
            val ncxItem = ncxId?.let { manifest[it] }
                ?: manifest.values.firstOrNull { it.mediaType.contains("ncx", true) }
            val navItem = manifest.values.firstOrNull { "nav" in it.properties }

            if (navItem != null) {
                val navZipPath = resolveZipPath(opfDir, navItem.href)
                findZipEntryIgnoreCase(zip, navZipPath)?.let { entry ->
                    val navDir = navZipPath.substringBeforeLast('/', "")
                    zip.getInputStream(entry).use {
                        tocItems += parseNavXhtml(it, navDir, hrefToChapterIndex)
                    }
                }
            }
            if (tocItems.isEmpty() && ncxItem != null) {
                val ncxZipPath = resolveZipPath(opfDir, ncxItem.href)
                findZipEntryIgnoreCase(zip, ncxZipPath)?.let { entry ->
                    val ncxDir = ncxZipPath.substringBeforeLast('/', "")
                    zip.getInputStream(entry).use {
                        tocItems += parseNcx(it, ncxDir, hrefToChapterIndex)
                    }
                }
            }

            // Parse chapters
            val chapters = mutableListOf<BookChapter>()
            var totalWords = 0

            spineItems.forEachIndexed { idx, item ->
                val zipPath = resolveZipPath(opfDir, item.href)
                val chapterDir = zipPath.substringBeforeLast('/', "")
                val entry = findZipEntryIgnoreCase(zip, zipPath) ?: return@forEachIndexed
                val rawHtml = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }

                val blocks = HtmlBlockParser.parseHtmlToBlocks(
                    html = rawHtml,
                    resolveImagePath = { src ->
                        if (imageCacheDir == null) null
                        else extractInlineImage(zip, resolveZipPath(chapterDir, src), imageCacheDir, bookUniqueKey)
                    }
                )

                val tocTitle = tocItems.firstOrNull { it.chapterIndex == idx }?.title
                val headingTitle = blocks.filterIsInstance<TextBlock.Heading>().firstOrNull()?.text
                val chapterTitle = tocTitle ?: headingTitle ?: "Chapter ${idx + 1}"

                val plainText = blocks.joinToString("\n\n") { block ->
                    when (block) {
                        is TextBlock.Heading -> block.text
                        is TextBlock.Paragraph -> block.text
                        is TextBlock.ImageBlock -> block.caption
                        is TextBlock.Divider -> ""
                    }
                }.trim()

                val words = countWords(plainText)
                totalWords += words

                if (blocks.isNotEmpty() || plainText.isNotEmpty()) {
                    chapters += BookChapter(
                        index = chapters.size,
                        title = chapterTitle,
                        blocks = blocks,
                        plainText = plainText,
                        wordCount = words
                    )
                }
            }

            val finalChapters = chapters.ifEmpty {
                listOf(
                    BookChapter(
                        index = 0,
                        title = title,
                        blocks = listOf(TextBlock.Paragraph("No readable text content found in this EPUB.", 0)),
                        plainText = "No readable text content found in this EPUB.",
                        wordCount = 9
                    )
                )
            }

            val finalToc = tocItems
                .filter { it.chapterIndex in finalChapters.indices }
                .ifEmpty {
                    finalChapters.map { TocItem(it.title, it.index, 0) }
                }

            return EpubExtractResult(
                parsedBook = ParsedBook(
                    title = title,
                    author = author,
                    description = description,
                    chapters = finalChapters,
                    toc = finalToc,
                    totalWords = totalWords
                ),
                extractedCoverPath = savedCoverPath
            )
        }
    }

    private fun extractInlineImage(
        zip: ZipFile,
        zipPath: String,
        cacheDir: File,
        bookKey: String
    ): String? {
        val entry = findZipEntryIgnoreCase(zip, zipPath) ?: return null
        val targetDir = File(cacheDir, bookKey).apply { mkdirs() }
        val safeName = zipPath.replace('/', '_').replace("..", "_")
        val outFile = File(targetDir, safeName)
        if (!outFile.exists()) {
            runCatching {
                zip.getInputStream(entry).use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
            }.onFailure { return null }
        }
        return outFile.absolutePath
    }

    private fun createSafeXmlParser(stream: InputStream, processNamespaces: Boolean): XmlPullParser {
        val raw = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val sanitized = raw.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        return Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, processNamespaces)
            setInput(sanitized.reader())
        }
    }

    private fun parseContainerXml(stream: InputStream): String? {
        val parser = createSafeXmlParser(stream, processNamespaces = false)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.equals("rootfile", ignoreCase = true)) {
                val path = parser.getAttributeValue(null, "full-path")
                if (!path.isNullOrBlank()) return path
            }
            event = parser.next()
        }
        return null
    }

    private fun parseNcx(
        stream: InputStream,
        ncxDir: String,
        hrefToChapter: Map<String, Int>
    ): List<TocItem> {
        val items = mutableListOf<TocItem>()
        val parser = createSafeXmlParser(stream, processNamespaces = false)
        var event = parser.eventType
        var currentLabel = ""
        var inNavLabel = false
        var depth = -1

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name.lowercase()) {
                    "navpoint" -> depth++
                    "navlabel" -> inNavLabel = true
                    "text" -> if (inNavLabel) currentLabel = safeNextText(parser).trim()
                    "content" -> {
                        val src = parser.getAttributeValue(null, "src")
                        if (!src.isNullOrBlank() && currentLabel.isNotBlank()) {
                            val cleanSrc = decodeHref(src.substringBefore('#'))
                            val resolved = resolveZipPath(ncxDir, cleanSrc)
                            val chIdx = hrefToChapter[resolved]
                                ?: hrefToChapter[cleanSrc]
                                ?: hrefToChapter[cleanSrc.substringAfterLast('/')]
                            if (chIdx != null) {
                                items += TocItem(currentLabel, chIdx, depth.coerceAtLeast(0))
                            }
                            currentLabel = ""
                        }
                    }
                }
                XmlPullParser.END_TAG -> when (parser.name.lowercase()) {
                    "navpoint" -> depth--
                    "navlabel" -> inNavLabel = false
                }
            }
            event = parser.next()
        }
        return items
    }

    private fun parseNavXhtml(
        stream: InputStream,
        navDir: String,
        hrefToChapter: Map<String, Int>
    ): List<TocItem> {
        val html = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val items = mutableListOf<TocItem>()
        val linkRegex = Regex("""<a\s+[^>]*href\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        for (match in linkRegex.findAll(html)) {
            val href = decodeHref(match.groupValues[1].substringBefore('#'))
            val label = stripHtmlTags(match.groupValues[2]).trim()
            if (label.isNotEmpty()) {
                val resolved = resolveZipPath(navDir, href)
                val chIdx = hrefToChapter[resolved]
                    ?: hrefToChapter[href]
                    ?: hrefToChapter[href.substringAfterLast('/')]
                if (chIdx != null) {
                    items += TocItem(label, chIdx, 0)
                }
            }
        }
        return items
    }

    private fun safeNextText(parser: XmlPullParser): String {
        return runCatching { parser.nextText() }.getOrDefault("")
    }

    private fun decodeHref(raw: String): String {
        return runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
    }

    private fun resolveZipPath(baseDir: String, relative: String): String {
        val cleanRel = relative.trimStart('/')
        val combined = if (baseDir.isEmpty()) cleanRel else "$baseDir/$cleanRel"
        val parts = mutableListOf<String>()
        for (segment in combined.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts.add(segment)
            }
        }
        return parts.joinToString("/")
    }

    private fun findZipEntryIgnoreCase(zip: ZipFile, path: String) =
        zip.getEntry(path) ?: zip.entries().asSequence().firstOrNull {
            it.name.equals(path, ignoreCase = true)
        }

    fun stripHtmlTags(raw: String): String =
        raw.replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun countWords(text: String): Int =
        if (text.isBlank()) 0 else text.trim().split(Regex("\\s+")).size
}

object HtmlBlockParser {
    private val bodyRegex = Regex("""<body[^>]*>(.*)</body>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val scriptStyleRegex = Regex("""<(script|style|head|title)[^>]*>.*?</\1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val blockTagRegex = Regex(
        """<(h[1-6]|p|blockquote|pre|li|hr|img|div)([^>]*)>(.*?)</\1>|<(hr|img)([^>]*)/?>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    fun parseHtmlToBlocks(
        html: String,
        resolveImagePath: (String) -> String? = { null }
    ): List<TextBlock> {
        val cleaned = scriptStyleRegex.replace(html, "")
        val body = bodyRegex.find(cleaned)?.groupValues?.get(1) ?: cleaned
        val blocks = mutableListOf<TextBlock>()
        var blockIdx = 0

        val matches = blockTagRegex.findAll(body).toList()
        if (matches.isEmpty()) {
            val plain = decodeEntities(body.replace(Regex("<[^>]+>"), " ")).trim()
            if (plain.isNotEmpty()) {
                plain.split(Regex("\n{2,}")).forEach { para ->
                    val t = para.trim()
                    if (t.isNotEmpty()) {
                        blocks += TextBlock.Paragraph(t, blockIdx++)
                    }
                }
            }
            return blocks
        }

        for (match in matches) {
            val tag = (match.groupValues[1].ifEmpty { match.groupValues[4] }).lowercase()
            val attrs = match.groupValues[2].ifEmpty { match.groupValues[5] }
            val inner = match.groupValues[3]

            when {
                tag == "hr" -> blocks += TextBlock.Divider(blockIdx++)
                tag == "img" -> {
                    val src = Regex("""src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                        .find(attrs)?.groupValues?.get(1)
                    val alt = Regex("""alt\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
                        .find(attrs)?.groupValues?.get(1) ?: ""
                    if (!src.isNullOrBlank()) {
                        val path = resolveImagePath(src)
                        if (path != null) {
                            blocks += TextBlock.ImageBlock(path, alt, blockIdx++)
                        }
                    }
                }
                tag.startsWith("h") -> {
                    val level = tag.drop(1).toIntOrNull() ?: 2
                    val text = cleanText(inner)
                    if (text.isNotEmpty()) {
                        blocks += TextBlock.Heading(level, text, blockIdx++)
                    }
                }
                tag == "div" && inner.contains(Regex("<(p|h[1-6]|blockquote|div)", RegexOption.IGNORE_CASE)) -> {
                    // Recurse into nested containers if needed
                    val nested = parseHtmlToBlocks(inner, resolveImagePath)
                    nested.forEach { b ->
                        when (b) {
                            is TextBlock.Heading -> blocks += b.copy(blockIndex = blockIdx++)
                            is TextBlock.Paragraph -> blocks += b.copy(blockIndex = blockIdx++)
                            is TextBlock.ImageBlock -> blocks += b.copy(blockIndex = blockIdx++)
                            is TextBlock.Divider -> blocks += b.copy(blockIndex = blockIdx++)
                        }
                    }
                }
                else -> {
                    // Check for embedded <img> inside <p>
                    val imgMatch = Regex("""<img\s+([^>]*)/?>""", RegexOption.IGNORE_CASE).find(inner)
                    if (imgMatch != null) {
                        val src = Regex("""src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                            .find(imgMatch.groupValues[1])?.groupValues?.get(1)
                        if (!src.isNullOrBlank()) {
                            val path = resolveImagePath(src)
                            if (path != null) {
                                blocks += TextBlock.ImageBlock(path, "", blockIdx++)
                            }
                        }
                    }

                    val (text, spans) = parseInlineSpans(inner)
                    val trimmed = text.trim()
                    if (trimmed.isNotEmpty()) {
                        val finalPrefix = if (tag == "li") "• " else ""
                        val shiftedSpans = if (finalPrefix.isEmpty()) spans else spans.map {
                            it.copy(start = it.start + finalPrefix.length, end = it.end + finalPrefix.length)
                        }
                        blocks += TextBlock.Paragraph(
                            text = finalPrefix + trimmed,
                            blockIndex = blockIdx++,
                            isQuote = tag == "blockquote",
                            isCode = tag == "pre",
                            spans = shiftedSpans
                        )
                    }
                }
            }
        }
        return blocks
    }

    private fun parseInlineSpans(htmlFragment: String): Pair<String, List<InlineSpan>> {
        val withLineBreaks = htmlFragment.replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
        val tokenRegex = Regex("""<(/?)(b|strong|i|em|u|code)\b[^>]*>|<[^>]+>""", RegexOption.IGNORE_CASE)
        val out = StringBuilder()
        val spans = mutableListOf<InlineSpan>()
        val activeStarts = mutableMapOf<InlineSpanType, Int>()

        var lastIndex = 0
        for (match in tokenRegex.findAll(withLineBreaks)) {
            if (match.range.first > lastIndex) {
                val chunk = decodeEntities(withLineBreaks.substring(lastIndex, match.range.first))
                appendCollapsedWhitespace(out, chunk)
            }
            val isClosing = match.groupValues[1] == "/"
            val tagName = match.groupValues[2].lowercase()
            val spanType = when (tagName) {
                "b", "strong" -> InlineSpanType.BOLD
                "i", "em" -> InlineSpanType.ITALIC
                "u" -> InlineSpanType.UNDERLINE
                "code" -> InlineSpanType.CODE
                else -> null
            }
            if (spanType != null) {
                if (!isClosing) {
                    activeStarts[spanType] = out.length
                } else {
                    val start = activeStarts.remove(spanType)
                    if (start != null && out.length > start) {
                        spans += InlineSpan(start, out.length, spanType)
                    }
                }
            }
            lastIndex = match.range.last + 1
        }
        if (lastIndex < withLineBreaks.length) {
            appendCollapsedWhitespace(out, decodeEntities(withLineBreaks.substring(lastIndex)))
        }
        val rawStr = out.toString()
        val leadingTrim = rawStr.length - rawStr.trimStart().length
        val trimmed = rawStr.trim()
        val adjusted = spans.mapNotNull {
            val s = (it.start - leadingTrim).coerceAtLeast(0)
            val e = (it.end - leadingTrim).coerceAtMost(trimmed.length)
            if (e > s) InlineSpan(s, e, it.type) else null
        }
        return trimmed to adjusted
    }

    private fun appendCollapsedWhitespace(sb: StringBuilder, text: String) {
        val normalized = text.replace(Regex("[ \\t\\r]+"), " ")
        sb.append(normalized)
    }

    private fun cleanText(raw: String): String =
        decodeEntities(raw.replace(Regex("<[^>]+>"), " "))
            .replace(Regex("\\s+"), " ")
            .trim()

    fun decodeEntities(input: String): String =
        input.replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
            .replace("&lsquo;", "‘")
            .replace("&rsquo;", "’")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")
            .replace(Regex("&#(\\d+);")) { m ->
                m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
            }
}
