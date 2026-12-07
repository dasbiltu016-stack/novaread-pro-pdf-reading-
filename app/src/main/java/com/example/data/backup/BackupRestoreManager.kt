package com.example.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.NovaReadDatabase
import com.example.data.local.entity.BookEntity
import com.example.data.local.entity.BookmarkEntity
import com.example.data.local.entity.HighlightEntity
import com.example.data.local.entity.PdfStrokeEntity
import com.example.data.local.entity.ReadingSessionEntity
import com.example.data.local.entity.ShelfEntity
import com.example.data.local.entity.VocabWordEntity
import com.example.data.model.BookFormat
import com.example.data.model.ReadingStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupSummary(
    val booksCount: Int,
    val bookmarksCount: Int,
    val highlightsCount: Int,
    val strokesCount: Int,
    val sessionsCount: Int,
    val vocabCount: Int
)

class BackupRestoreManager(
    private val context: Context,
    private val database: NovaReadDatabase,
    private val booksDir: File,
    private val coversDir: File
) {

    suspend fun exportBackupToUri(uri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                exportBackupToStream(out)
            } ?: throw IllegalStateException("Could not open destination file for backup")
        }
    }

    suspend fun restoreBackupFromUri(uri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                restoreBackupFromStream(input)
            } ?: throw IllegalStateException("Could not open selected backup ZIP")
        }
    }

    suspend fun exportBackupToStream(outputStream: OutputStream): BackupSummary = withContext(Dispatchers.IO) {
        val books = database.bookDao().getAllBooksSnapshot()
        val shelves = database.shelfDao().getAllShelvesSnapshot()
        val bookmarks = database.bookmarkDao().getAllBookmarksSnapshot()
        val highlights = database.highlightDao().getAllHighlightsSnapshot()
        val strokes = database.pdfStrokeDao().getAllStrokesSnapshot()
        val sessions = database.readingSessionDao().getAllSessionsSnapshot()
        val vocab = database.vocabDao().getAllVocabSnapshot()

        val manifestJson = buildManifestJson(
            books = books,
            shelves = shelves,
            bookmarks = bookmarks,
            highlights = highlights,
            strokes = strokes,
            sessions = sessions,
            vocab = vocab
        )

        ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
            // 1. Write manifest.json
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(manifestJson.toString(2).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            val writtenEntries = mutableSetOf<String>()

            // 2. Write book files and covers
            for (book in books) {
                val bookFile = File(book.filePath)
                if (bookFile.exists() && bookFile.isFile) {
                    val entryName = "books/${book.id}_${sanitizeFileName(bookFile.name)}"
                    if (writtenEntries.add(entryName)) {
                        zos.putNextEntry(ZipEntry(entryName))
                        bookFile.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
                val coverFile = book.coverPath?.let { File(it) }
                if (coverFile != null && coverFile.exists() && coverFile.isFile) {
                    val coverEntry = "covers/${book.id}_${sanitizeFileName(coverFile.name)}"
                    if (writtenEntries.add(coverEntry)) {
                        zos.putNextEntry(ZipEntry(coverEntry))
                        coverFile.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }
        }

        BackupSummary(
            booksCount = books.size,
            bookmarksCount = bookmarks.size,
            highlightsCount = highlights.size,
            strokesCount = strokes.size,
            sessionsCount = sessions.size,
            vocabCount = vocab.size
        )
    }

    suspend fun restoreBackupFromStream(inputStream: InputStream): BackupSummary = withContext(Dispatchers.IO) {
        booksDir.mkdirs()
        coversDir.mkdirs()

        var manifestRaw: String? = null
        val restoredBookFiles = mutableMapOf<String, File>() // zip entry name -> extracted File
        val restoredCoverFiles = mutableMapOf<String, File>()
        val batchSuffix = UUID.randomUUID().toString().take(6)

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name.replace('\\', '/')
                    when {
                        name == "manifest.json" -> {
                            manifestRaw = zis.readBytes().toString(Charsets.UTF_8)
                        }
                        name.startsWith("books/") -> {
                            val safeName = sanitizeFileName(name.removePrefix("books/"))
                            if (safeName.isNotBlank()) {
                                val outFile = File(booksDir, "restored_${batchSuffix}_$safeName")
                                outFile.outputStream().use { zis.copyTo(it) }
                                restoredBookFiles[name] = outFile
                            }
                        }
                        name.startsWith("covers/") -> {
                            val safeName = sanitizeFileName(name.removePrefix("covers/"))
                            if (safeName.isNotBlank()) {
                                val outFile = File(coversDir, "restored_${batchSuffix}_$safeName")
                                outFile.outputStream().use { zis.copyTo(it) }
                                restoredCoverFiles[name] = outFile
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val jsonText = manifestRaw ?: throw IllegalArgumentException("Invalid backup ZIP: missing manifest.json")
        val root = JSONObject(jsonText)

        var restoredBooks = 0
        var restoredBookmarks = 0
        var restoredHighlights = 0
        var restoredStrokes = 0
        var restoredSessions = 0
        var restoredVocab = 0

        database.withTransaction {
            val shelfDao = database.shelfDao()
            val bookDao = database.bookDao()
            val bookmarkDao = database.bookmarkDao()
            val highlightDao = database.highlightDao()
            val strokeDao = database.pdfStrokeDao()
            val sessionDao = database.readingSessionDao()
            val vocabDao = database.vocabDao()

            // Restore shelves
            val existingShelves = shelfDao.getAllShelvesSnapshot().map { it.name }.toMutableSet()
            val shelvesArr = root.optJSONArray("shelves") ?: JSONArray()
            for (i in 0 until shelvesArr.length()) {
                val obj = shelvesArr.getJSONObject(i)
                val shelfName = obj.optString("name").trim()
                if (shelfName.isNotEmpty() && shelfName !in existingShelves) {
                    shelfDao.insertShelf(
                        ShelfEntity(
                            name = shelfName,
                            accentHex = obj.optLong("accentHex", 0xFFE8B86D),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                    existingShelves += shelfName
                }
            }

            // Restore books and build oldId -> newId mapping
            val existingBooks = bookDao.getAllBooksSnapshot()
            val oldToNewBookId = mutableMapOf<Long, Long>()
            val booksArr = root.optJSONArray("books") ?: JSONArray()

            for (i in 0 until booksArr.length()) {
                val obj = booksArr.getJSONObject(i)
                val oldId = obj.getLong("id")
                val title = obj.getString("title")
                val format = runCatching { BookFormat.valueOf(obj.getString("format")) }.getOrDefault(BookFormat.TXT)
                val sizeBytes = obj.optLong("fileSizeBytes", 0L)
                val zipBookEntry = obj.optString("zipBookEntry", "")
                val zipCoverEntry = obj.optString("zipCoverEntry", "")

                val extractedBookFile = restoredBookFiles[zipBookEntry]
                val extractedCoverFile = restoredCoverFiles[zipCoverEntry]

                val matchingExisting = existingBooks.firstOrNull {
                    it.title == title && it.format == format && (sizeBytes == 0L || it.fileSizeBytes == sizeBytes)
                }

                if (matchingExisting != null) {
                    val updatedFilePath = if (!File(matchingExisting.filePath).exists() && extractedBookFile != null) {
                        extractedBookFile.absolutePath
                    } else {
                        extractedBookFile?.delete()
                        matchingExisting.filePath
                    }
                    val updatedCoverPath = if ((matchingExisting.coverPath == null || !File(matchingExisting.coverPath).exists()) && extractedCoverFile != null) {
                        extractedCoverFile.absolutePath
                    } else {
                        extractedCoverFile?.delete()
                        matchingExisting.coverPath
                    }
                    val incomingProgress = obj.optDouble("progressPercent", 0.0).toFloat()
                    val useIncomingProgress = incomingProgress > matchingExisting.progressPercent ||
                        obj.optLong("lastReadAt", 0L) > matchingExisting.lastReadAt

                    bookDao.updateBook(
                        matchingExisting.copy(
                            filePath = updatedFilePath,
                            coverPath = updatedCoverPath,
                            currentChapterIndex = if (useIncomingProgress) obj.optInt("currentChapterIndex", matchingExisting.currentChapterIndex) else matchingExisting.currentChapterIndex,
                            currentPageIndex = if (useIncomingProgress) obj.optInt("currentPageIndex", matchingExisting.currentPageIndex) else matchingExisting.currentPageIndex,
                            progressPercent = if (useIncomingProgress) incomingProgress else matchingExisting.progressPercent,
                            readingStatus = if (useIncomingProgress) runCatching { ReadingStatus.valueOf(obj.optString("readingStatus")) }.getOrDefault(matchingExisting.readingStatus) else matchingExisting.readingStatus,
                            isFavorite = matchingExisting.isFavorite || obj.optBoolean("isFavorite", false),
                            shelfName = obj.optString("shelfName", matchingExisting.shelfName),
                            tags = obj.optString("tags", matchingExisting.tags),
                            totalReadingSeconds = maxOf(matchingExisting.totalReadingSeconds, obj.optLong("totalReadingSeconds", 0L))
                        )
                    )
                    oldToNewBookId[oldId] = matchingExisting.id
                    restoredBooks++
                } else if (extractedBookFile != null && extractedBookFile.exists()) {
                    val newId = bookDao.insertBook(
                        BookEntity(
                            title = title,
                            author = obj.optString("author", "Unknown Author"),
                            description = obj.optString("description", ""),
                            format = format,
                            filePath = extractedBookFile.absolutePath,
                            coverPath = extractedCoverFile?.absolutePath,
                            fileSizeBytes = sizeBytes.takeIf { it > 0L } ?: extractedBookFile.length(),
                            totalChapters = obj.optInt("totalChapters", 1),
                            currentChapterIndex = obj.optInt("currentChapterIndex", 0),
                            currentPageIndex = obj.optInt("currentPageIndex", 0),
                            progressPercent = obj.optDouble("progressPercent", 0.0).toFloat(),
                            isFavorite = obj.optBoolean("isFavorite", false),
                            readingStatus = runCatching { ReadingStatus.valueOf(obj.optString("readingStatus")) }.getOrDefault(ReadingStatus.UNREAD),
                            shelfName = obj.optString("shelfName", "General"),
                            tags = obj.optString("tags", ""),
                            wordCount = obj.optInt("wordCount", 0),
                            lastReadAt = obj.optLong("lastReadAt", 0L),
                            addedAt = obj.optLong("addedAt", System.currentTimeMillis()),
                            totalReadingSeconds = obj.optLong("totalReadingSeconds", 0L),
                            isBundledSample = obj.optBoolean("isBundledSample", false)
                        )
                    )
                    oldToNewBookId[oldId] = newId
                    restoredBooks++
                }
            }

            // Restore bookmarks
            val existingBookmarks = bookmarkDao.getAllBookmarksSnapshot()
            val bookmarksArr = root.optJSONArray("bookmarks") ?: JSONArray()
            for (i in 0 until bookmarksArr.length()) {
                val obj = bookmarksArr.getJSONObject(i)
                val targetBookId = oldToNewBookId[obj.getLong("bookId")] ?: continue
                val chIdx = obj.optInt("chapterIndex", 0)
                val pgIdx = obj.optInt("pageIndex", 0)
                val label = obj.optString("label", "Bookmark")
                val exists = existingBookmarks.any {
                    it.bookId == targetBookId && it.chapterIndex == chIdx && it.pageIndex == pgIdx && it.label == label
                }
                if (!exists) {
                    bookmarkDao.insertBookmark(
                        BookmarkEntity(
                            bookId = targetBookId,
                            chapterIndex = chIdx,
                            chapterTitle = obj.optString("chapterTitle", ""),
                            pageIndex = pgIdx,
                            label = label,
                            excerpt = obj.optString("excerpt", ""),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                    restoredBookmarks++
                }
            }

            // Restore highlights & notes
            val existingHighlights = highlightDao.getAllHighlightsSnapshot()
            val highlightsArr = root.optJSONArray("highlights") ?: JSONArray()
            for (i in 0 until highlightsArr.length()) {
                val obj = highlightsArr.getJSONObject(i)
                val targetBookId = oldToNewBookId[obj.getLong("bookId")] ?: continue
                val chIdx = obj.optInt("chapterIndex", 0)
                val bIdx = obj.optInt("blockIndex", 0)
                val text = obj.optString("selectedText", "")
                val exists = existingHighlights.any {
                    it.bookId == targetBookId && it.chapterIndex == chIdx && it.blockIndex == bIdx && it.selectedText == text
                }
                if (!exists && text.isNotBlank()) {
                    highlightDao.insertHighlight(
                        HighlightEntity(
                            bookId = targetBookId,
                            chapterIndex = chIdx,
                            chapterTitle = obj.optString("chapterTitle", ""),
                            blockIndex = bIdx,
                            startChar = obj.optInt("startChar", 0),
                            endChar = obj.optInt("endChar", text.length),
                            selectedText = text,
                            note = obj.optString("note", ""),
                            colorName = obj.optString("colorName", "SOLAR_YELLOW"),
                            styleName = obj.optString("styleName", "BACKGROUND"),
                            pdfPage = obj.optInt("pdfPage", -1),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                    restoredHighlights++
                }
            }

            // Restore PDF strokes
            val existingStrokes = strokeDao.getAllStrokesSnapshot()
            val strokesArr = root.optJSONArray("pdfStrokes") ?: JSONArray()
            for (i in 0 until strokesArr.length()) {
                val obj = strokesArr.getJSONObject(i)
                val targetBookId = oldToNewBookId[obj.getLong("bookId")] ?: continue
                val pageIndex = obj.optInt("pageIndex", 0)
                val pts = obj.optString("pointsSerialized", "")
                val exists = existingStrokes.any {
                    it.bookId == targetBookId && it.pageIndex == pageIndex && it.pointsSerialized == pts
                }
                if (!exists && pts.isNotBlank()) {
                    strokeDao.insertStroke(
                        PdfStrokeEntity(
                            bookId = targetBookId,
                            pageIndex = pageIndex,
                            colorHex = obj.optLong("colorHex", 0xFFE53935),
                            strokeWidth = obj.optDouble("strokeWidth", 6.0).toFloat(),
                            isHighlighter = obj.optBoolean("isHighlighter", false),
                            pointsSerialized = pts,
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                    restoredStrokes++
                }
            }

            // Restore reading sessions
            val existingSessions = sessionDao.getAllSessionsSnapshot()
            val sessionsArr = root.optJSONArray("readingSessions") ?: JSONArray()
            for (i in 0 until sessionsArr.length()) {
                val obj = sessionsArr.getJSONObject(i)
                val targetBookId = oldToNewBookId[obj.getLong("bookId")] ?: continue
                val startedAt = obj.optLong("startedAt", 0L)
                val dateKey = obj.optString("dateKey", "")
                val exists = existingSessions.any { it.bookId == targetBookId && it.startedAt == startedAt }
                if (!exists && dateKey.isNotBlank()) {
                    sessionDao.insertSession(
                        ReadingSessionEntity(
                            bookId = targetBookId,
                            dateKey = dateKey,
                            durationSeconds = obj.optLong("durationSeconds", 0L),
                            pagesTurned = obj.optInt("pagesTurned", 0),
                            wordsRead = obj.optInt("wordsRead", 0),
                            startedAt = startedAt
                        )
                    )
                    restoredSessions++
                }
            }

            // Restore vocabulary flashcards
            val vocabArr = root.optJSONArray("vocabWords") ?: JSONArray()
            for (i in 0 until vocabArr.length()) {
                val obj = vocabArr.getJSONObject(i)
                val word = obj.optString("word", "").trim()
                if (word.isNotEmpty() && vocabDao.findWord(word) == null) {
                    vocabDao.insertWord(
                        VocabWordEntity(
                            word = word,
                            phonetic = obj.optString("phonetic", ""),
                            partOfSpeech = obj.optString("partOfSpeech", ""),
                            definition = obj.optString("definition", ""),
                            exampleSentence = obj.optString("exampleSentence", ""),
                            bookTitle = obj.optString("bookTitle", ""),
                            masteryLevel = obj.optInt("masteryLevel", 0),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                    restoredVocab++
                }
            }
        }

        BackupSummary(
            booksCount = restoredBooks,
            bookmarksCount = restoredBookmarks,
            highlightsCount = restoredHighlights,
            strokesCount = restoredStrokes,
            sessionsCount = restoredSessions,
            vocabCount = restoredVocab
        )
    }

    private fun buildManifestJson(
        books: List<BookEntity>,
        shelves: List<ShelfEntity>,
        bookmarks: List<BookmarkEntity>,
        highlights: List<HighlightEntity>,
        strokes: List<PdfStrokeEntity>,
        sessions: List<ReadingSessionEntity>,
        vocab: List<VocabWordEntity>
    ): JSONObject {
        return JSONObject().apply {
            put("version", 1)
            put("appName", "NovaRead Pro")
            put("exportedAt", System.currentTimeMillis())

            put("shelves", JSONArray().apply {
                shelves.forEach { s ->
                    put(JSONObject().apply {
                        put("name", s.name)
                        put("accentHex", s.accentHex)
                        put("createdAt", s.createdAt)
                    })
                }
            })

            put("books", JSONArray().apply {
                books.forEach { b ->
                    val bookFile = File(b.filePath)
                    val coverFile = b.coverPath?.let { File(it) }
                    put(JSONObject().apply {
                        put("id", b.id)
                        put("title", b.title)
                        put("author", b.author)
                        put("description", b.description)
                        put("format", b.format.name)
                        put("fileSizeBytes", b.fileSizeBytes)
                        put("zipBookEntry", if (bookFile.exists()) "books/${b.id}_${sanitizeFileName(bookFile.name)}" else "")
                        put("zipCoverEntry", if (coverFile != null && coverFile.exists()) "covers/${b.id}_${sanitizeFileName(coverFile.name)}" else "")
                        put("totalChapters", b.totalChapters)
                        put("currentChapterIndex", b.currentChapterIndex)
                        put("currentPageIndex", b.currentPageIndex)
                        put("progressPercent", b.progressPercent.toDouble())
                        put("isFavorite", b.isFavorite)
                        put("readingStatus", b.readingStatus.name)
                        put("shelfName", b.shelfName)
                        put("tags", b.tags)
                        put("wordCount", b.wordCount)
                        put("lastReadAt", b.lastReadAt)
                        put("addedAt", b.addedAt)
                        put("totalReadingSeconds", b.totalReadingSeconds)
                        put("isBundledSample", b.isBundledSample)
                    })
                }
            })

            put("bookmarks", JSONArray().apply {
                bookmarks.forEach { bm ->
                    put(JSONObject().apply {
                        put("bookId", bm.bookId)
                        put("chapterIndex", bm.chapterIndex)
                        put("chapterTitle", bm.chapterTitle)
                        put("pageIndex", bm.pageIndex)
                        put("label", bm.label)
                        put("excerpt", bm.excerpt)
                        put("createdAt", bm.createdAt)
                    })
                }
            })

            put("highlights", JSONArray().apply {
                highlights.forEach { hl ->
                    put(JSONObject().apply {
                        put("bookId", hl.bookId)
                        put("chapterIndex", hl.chapterIndex)
                        put("chapterTitle", hl.chapterTitle)
                        put("blockIndex", hl.blockIndex)
                        put("startChar", hl.startChar)
                        put("endChar", hl.endChar)
                        put("selectedText", hl.selectedText)
                        put("note", hl.note)
                        put("colorName", hl.colorName)
                        put("styleName", hl.styleName)
                        put("pdfPage", hl.pdfPage)
                        put("createdAt", hl.createdAt)
                        put("updatedAt", hl.updatedAt)
                    })
                }
            })

            put("pdfStrokes", JSONArray().apply {
                strokes.forEach { st ->
                    put(JSONObject().apply {
                        put("bookId", st.bookId)
                        put("pageIndex", st.pageIndex)
                        put("colorHex", st.colorHex)
                        put("strokeWidth", st.strokeWidth.toDouble())
                        put("isHighlighter", st.isHighlighter)
                        put("pointsSerialized", st.pointsSerialized)
                        put("createdAt", st.createdAt)
                    })
                }
            })

            put("readingSessions", JSONArray().apply {
                sessions.forEach { se ->
                    put(JSONObject().apply {
                        put("bookId", se.bookId)
                        put("dateKey", se.dateKey)
                        put("durationSeconds", se.durationSeconds)
                        put("pagesTurned", se.pagesTurned)
                        put("wordsRead", se.wordsRead)
                        put("startedAt", se.startedAt)
                    })
                }
            })

            put("vocabWords", JSONArray().apply {
                vocab.forEach { vw ->
                    put(JSONObject().apply {
                        put("word", vw.word)
                        put("phonetic", vw.phonetic)
                        put("partOfSpeech", vw.partOfSpeech)
                        put("definition", vw.definition)
                        put("exampleSentence", vw.exampleSentence)
                        put("bookTitle", vw.bookTitle)
                        put("masteryLevel", vw.masteryLevel)
                        put("createdAt", vw.createdAt)
                    })
                }
            })
        }
    }

    private fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
        return base.replace(Regex("[^A-Za-z0-9._-]"), "_")
    }
}
