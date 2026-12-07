package com.example.data.repository

import android.net.Uri
import com.example.data.local.dao.BookDao
import com.example.data.local.dao.BookmarkDao
import com.example.data.local.dao.HighlightDao
import com.example.data.local.dao.PdfStrokeDao
import com.example.data.local.dao.ReadingSessionDao
import com.example.data.local.dao.ShelfDao
import com.example.data.local.dao.VocabDao
import com.example.data.local.entity.BookEntity
import com.example.data.local.entity.BookmarkEntity
import com.example.data.local.entity.HighlightEntity
import com.example.data.local.entity.PdfStrokeEntity
import com.example.data.local.entity.ReadingSessionEntity
import com.example.data.local.entity.ShelfEntity
import com.example.data.local.entity.VocabWordEntity
import com.example.data.model.ReadingStatus
import com.example.data.parser.BookImporter
import com.example.data.parser.SampleLibrarySeeder
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LibraryRepository(
    private val bookDao: BookDao,
    private val shelfDao: ShelfDao,
    private val importer: BookImporter,
    private val seeder: SampleLibrarySeeder
) {
    val allBooks: Flow<List<BookEntity>> = bookDao.observeAllBooks()
    val shelves: Flow<List<ShelfEntity>> = shelfDao.observeShelves()

    suspend fun ensureSampleLibrarySeeded() = seeder.seedIfEmpty()

    suspend fun importUri(uri: Uri, shelfName: String = "General"): Result<BookEntity> {
        val result = importer.importFromUri(uri, shelfName)
        return result.map { entity ->
            val id = bookDao.insertBook(entity)
            entity.copy(id = id)
        }
    }

    suspend fun toggleFavorite(bookId: Long, favorite: Boolean) = bookDao.setFavorite(bookId, favorite)

    suspend fun updateBook(book: BookEntity) = bookDao.updateBook(book)

    suspend fun deleteBook(book: BookEntity) {
        runCatching { File(book.filePath).delete() }
        book.coverPath?.let { runCatching { File(it).delete() } }
        bookDao.deleteBookById(book.id)
    }

    suspend fun createShelf(name: String, accentHex: Long = 0xFFE8B86D) {
        if (name.isNotBlank()) shelfDao.insertShelf(ShelfEntity(name = name.trim(), accentHex = accentHex))
    }

    suspend fun deleteShelf(shelfId: Long) = shelfDao.deleteShelf(shelfId)
}

class ReaderRepository(
    private val bookDao: BookDao,
    private val bookmarkDao: BookmarkDao,
    private val highlightDao: HighlightDao,
    private val pdfStrokeDao: PdfStrokeDao,
    private val sessionDao: ReadingSessionDao,
    private val importer: BookImporter
) {
    fun observeBook(bookId: Long): Flow<BookEntity?> = bookDao.observeBookById(bookId)
    fun observeBookmarks(bookId: Long): Flow<List<BookmarkEntity>> = bookmarkDao.observeBookmarksForBook(bookId)
    fun observeHighlights(bookId: Long): Flow<List<HighlightEntity>> = highlightDao.observeHighlightsForBook(bookId)
    fun observeAllHighlights(): Flow<List<HighlightEntity>> = highlightDao.observeAllHighlights()
    fun observePdfStrokes(bookId: Long, pageIndex: Int): Flow<List<PdfStrokeEntity>> =
        pdfStrokeDao.observeStrokesForPage(bookId, pageIndex)

    suspend fun loadBookContent(book: BookEntity) = importer.loadParsedBook(book)

    suspend fun saveProgress(
        bookId: Long,
        chapterIndex: Int,
        pageIndex: Int,
        progressPercent: Float
    ) {
        val status = when {
            progressPercent >= 98f -> ReadingStatus.FINISHED
            progressPercent > 0f || chapterIndex > 0 || pageIndex > 0 -> ReadingStatus.READING
            else -> ReadingStatus.UNREAD
        }
        bookDao.updateReadingProgress(
            bookId = bookId,
            chapterIndex = chapterIndex,
            pageIndex = pageIndex,
            progressPercent = progressPercent.coerceIn(0f, 100f),
            status = status,
            lastReadAt = System.currentTimeMillis()
        )
    }

    suspend fun recordReadingSession(bookId: Long, durationSeconds: Long, pagesTurned: Int, wordsRead: Int) {
        if (durationSeconds < 3) return
        val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        sessionDao.insertSession(
            ReadingSessionEntity(
                bookId = bookId,
                dateKey = dateKey,
                durationSeconds = durationSeconds,
                pagesTurned = pagesTurned,
                wordsRead = wordsRead
            )
        )
        bookDao.addReadingSeconds(bookId, durationSeconds)
    }

    suspend fun addBookmark(bookmark: BookmarkEntity) = bookmarkDao.insertBookmark(bookmark)
    suspend fun deleteBookmark(id: Long) = bookmarkDao.deleteBookmarkById(id)

    suspend fun addHighlight(highlight: HighlightEntity) = highlightDao.insertHighlight(highlight)
    suspend fun updateHighlight(highlight: HighlightEntity) = highlightDao.updateHighlight(highlight)
    suspend fun deleteHighlight(id: Long) = highlightDao.deleteHighlightById(id)

    suspend fun addPdfStroke(stroke: PdfStrokeEntity) = pdfStrokeDao.insertStroke(stroke)
    suspend fun deletePdfStroke(id: Long) = pdfStrokeDao.deleteStrokeById(id)
    suspend fun clearPdfPageStrokes(bookId: Long, pageIndex: Int) = pdfStrokeDao.clearPageStrokes(bookId, pageIndex)
}

class StatsRepository(
    private val sessionDao: ReadingSessionDao,
    private val bookDao: BookDao,
    private val highlightDao: HighlightDao
) {
    val allSessions: Flow<List<ReadingSessionEntity>> = sessionDao.observeAllSessions()
    val allBooks: Flow<List<BookEntity>> = bookDao.observeAllBooks()
    val allHighlights: Flow<List<HighlightEntity>> = highlightDao.observeAllHighlights()
}

class VocabRepository(private val vocabDao: VocabDao) {
    val allVocab: Flow<List<VocabWordEntity>> = vocabDao.observeAllVocab()

    suspend fun saveWord(entry: VocabWordEntity) {
        val existing = vocabDao.findWord(entry.word)
        if (existing == null) {
            vocabDao.insertWord(entry)
        }
    }

    suspend fun updateMastery(id: Long, level: Int) = vocabDao.updateMastery(id, level.coerceIn(0, 2))
    suspend fun deleteWord(id: Long) = vocabDao.deleteWordById(id)
}
