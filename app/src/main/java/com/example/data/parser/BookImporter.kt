package com.example.data.parser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.entity.BookEntity
import com.example.data.model.BookFormat
import com.example.data.model.ParsedBook
import com.example.data.model.ReadingStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class BookImporter(private val context: Context) {

    val booksDir: File get() = File(context.filesDir, "books").apply { mkdirs() }
    val coversDir: File get() = File(context.filesDir, "covers").apply { mkdirs() }
    val inlineImagesDir: File get() = File(context.cacheDir, "book_images").apply { mkdirs() }

    suspend fun importFromUri(uri: Uri, shelfName: String = "General"): Result<BookEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val displayName = queryDisplayName(uri) ?: "imported_book_${System.currentTimeMillis()}.txt"
                val ext = displayName.substringAfterLast('.', "txt").lowercase()
                val format = BookFormat.fromExtension(ext)
                val uniqueKey = "book_${UUID.randomUUID().toString().take(8)}"
                val destFile = File(booksDir, "${uniqueKey}.$ext")

                context.contentResolver.openInputStream(uri)?.use { input ->
                    destFile.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("Unable to read selected file.")

                val baseTitle = displayName.substringBeforeLast('.').replace('_', ' ').trim()
                buildEntityFromFile(
                    file = destFile,
                    format = format,
                    fallbackTitle = baseTitle.ifEmpty { "Untitled Book" },
                    uniqueKey = uniqueKey,
                    shelfName = shelfName,
                    isBundledSample = false
                )
            }
        }

    suspend fun buildEntityFromFile(
        file: File,
        format: BookFormat,
        fallbackTitle: String,
        uniqueKey: String,
        shelfName: String = "General",
        isBundledSample: Boolean = false,
        customAuthor: String? = null,
        customPalette: Pair<Int, Int>? = null
    ): BookEntity = withContext(Dispatchers.IO) {
        var title = fallbackTitle
        var author = customAuthor ?: "Unknown Author"
        var description = ""
        var totalChapters = 1
        var wordCount = 0
        var coverPath: String? = null

        when (format) {
            BookFormat.EPUB -> {
                val res = EpubParser.parse(file, coversDir, inlineImagesDir, uniqueKey)
                title = res.parsedBook.title
                author = customAuthor ?: res.parsedBook.author
                description = res.parsedBook.description
                totalChapters = res.parsedBook.chapters.size
                wordCount = res.parsedBook.totalWords
                coverPath = res.extractedCoverPath
            }
            BookFormat.PDF -> {
                PdfDocumentEngine(file).use { engine ->
                    totalChapters = engine.getPageCount().coerceAtLeast(1)
                }
                val pdfCover = File(coversDir, "${uniqueKey}_cover.jpg")
                if (PdfDocumentEngine.renderCoverToFile(file, pdfCover)) {
                    coverPath = pdfCover.absolutePath
                }
                author = customAuthor ?: "PDF Document ($totalChapters pages)"
                description = "Portable Document Format • $totalChapters pages"
            }
            BookFormat.FB2 -> {
                val res = Fb2Parser.parse(file, coversDir, uniqueKey)
                title = res.parsedBook.title
                author = customAuthor ?: res.parsedBook.author
                description = res.parsedBook.description
                totalChapters = res.parsedBook.chapters.size
                wordCount = res.parsedBook.totalWords
                coverPath = res.extractedCoverPath
            }
            BookFormat.CBZ -> {
                val (parsed, cov) = CbzParser.parse(file, inlineImagesDir, coversDir, uniqueKey)
                title = parsed.title
                author = parsed.author
                description = parsed.description
                totalChapters = parsed.imagePages.size.coerceAtLeast(1)
                coverPath = cov
            }
            BookFormat.TXT, BookFormat.MD, BookFormat.HTML -> {
                val parsed = TextDocumentParser.parse(file, format, fallbackTitle)
                title = parsed.title
                author = customAuthor ?: parsed.author
                description = parsed.description
                totalChapters = parsed.chapters.size
                wordCount = parsed.totalWords
            }
        }

        if (coverPath == null) {
            val generatedCover = File(coversDir, "${uniqueKey}_cover.png")
            generateEditorialCover(title, author, format.label, generatedCover, customPalette)
            coverPath = generatedCover.absolutePath
        }

        BookEntity(
            title = title,
            author = author,
            description = description,
            format = format,
            filePath = file.absolutePath,
            coverPath = coverPath,
            fileSizeBytes = file.length(),
            totalChapters = totalChapters,
            currentChapterIndex = 0,
            currentPageIndex = 0,
            progressPercent = 0f,
            readingStatus = ReadingStatus.UNREAD,
            shelfName = shelfName,
            wordCount = wordCount,
            addedAt = System.currentTimeMillis(),
            isBundledSample = isBundledSample
        )
    }

    suspend fun loadParsedBook(book: BookEntity): ParsedBook = withContext(Dispatchers.IO) {
        val file = File(book.filePath)
        val key = file.nameWithoutExtension
        when (book.format) {
            BookFormat.EPUB -> EpubParser.parse(file, null, inlineImagesDir, key).parsedBook
            BookFormat.FB2 -> Fb2Parser.parse(file, null, key).parsedBook
            BookFormat.CBZ -> CbzParser.parse(file, inlineImagesDir, null, key).first
            BookFormat.TXT, BookFormat.MD, BookFormat.HTML -> TextDocumentParser.parse(file, book.format, book.title)
            BookFormat.PDF -> {
                val pageCount = PdfDocumentEngine(file).use { it.getPageCount() }
                val pageTexts = PdfDocumentEngine.extractAllPagesText(file, pageCount)
                val chapters = (0 until pageCount).map { idx ->
                    val txt = pageTexts.getOrElse(idx) { "" }
                    val words = if (txt.isBlank()) 0 else txt.split(Regex("\\s+")).count { it.isNotBlank() }
                    com.example.data.model.BookChapter(
                        index = idx,
                        title = "Page ${idx + 1}",
                        blocks = if (txt.isBlank()) emptyList() else listOf(com.example.data.model.TextBlock.Paragraph(txt, 0)),
                        plainText = txt,
                        wordCount = words
                    )
                }
                ParsedBook(
                    title = book.title,
                    author = book.author,
                    description = book.description,
                    chapters = chapters,
                    toc = (0 until pageCount).map { com.example.data.model.TocItem("Page ${it + 1}", it) },
                    totalWords = chapters.sumOf { it.wordCount }
                )
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }

    fun generateEditorialCover(
        title: String,
        author: String,
        formatBadge: String,
        outFile: File,
        paletteOverride: Pair<Int, Int>? = null
    ) {
        val palettes = listOf(
            0xFF1B263B.toInt() to 0xFF0D1321.toInt(), // Deep Navy
            0xFF4A1D24.toInt() to 0xFF280E12.toInt(), // Oxblood Burgundy
            0xFF1E3A2F.toInt() to 0xFF0F211A.toInt(), // Forest Emerald
            0xFF3A2D4C.toInt() to 0xFF1F172B.toInt(), // Plum Velvet
            0xFF4F3422.toInt() to 0xFF2A1A10.toInt(), // Roasted Espresso
            0xFF1E3648.toInt() to 0xFF101E29.toInt()  // Slate Teal
        )
        val (topColor, bottomColor) = paletteOverride ?: palettes[kotlin.math.abs(title.hashCode()) % palettes.size]

        val w = 480
        val h = 720
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), topColor, bottomColor, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Subtle spine crease shadow
        val spinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 32f, 0f, 0x55000000, 0x00000000, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, 32f, h.toFloat(), spinePaint)

        // Gold ornamental border frame
        val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE8B86D.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(RectF(42f, 36f, w - 30f, h - 36f), 8f, 8f, goldPaint)

        // Corner diamond accent
        val goldFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE8B86D.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawCircle(w / 2f + 6f, 108f, 5f, goldFill)

        // Title text wrapping
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFBF7EE.toInt()
            textSize = 44f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val words = title.split(" ")
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (titlePaint.measureText(candidate) <= w - 120f) {
                current = candidate
            } else {
                if (current.isNotEmpty()) lines += current
                current = word
            }
        }
        if (current.isNotEmpty()) lines += current

        var y = 210f
        lines.take(5).forEach { line ->
            canvas.drawText(line, w / 2f + 6f, y, titlePaint)
            y += 56f
        }

        // Author text
        val authorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE8B86D.toInt()
            textSize = 24f
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(author.take(32), w / 2f + 6f, h - 130f, authorPaint)

        // Format badge pill
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x33E8B86D
        }
        canvas.drawRoundRect(RectF(w / 2f - 48f, h - 98f, w / 2f + 60f, h - 66f), 16f, 16f, badgePaint)
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFBF7EE.toInt()
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(formatBadge, w / 2f + 6f, h - 76f, badgeTextPaint)

        outFile.parentFile?.mkdirs()
        outFile.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
    }
}
