package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.BookEntity
import com.example.data.local.entity.BookmarkEntity
import com.example.data.local.entity.HighlightEntity
import com.example.data.local.entity.PdfStrokeEntity
import com.example.data.local.entity.ReadingSessionEntity
import com.example.data.local.entity.ShelfEntity
import com.example.data.local.entity.VocabWordEntity
import com.example.data.model.ReadingStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY lastReadAt DESC, addedAt DESC")
    fun observeAllBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :bookId")
    fun observeBookById(bookId: Long): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :bookId")
    suspend fun getBookById(bookId: Long): BookEntity?

    @Query("SELECT * FROM books ORDER BY lastReadAt DESC, addedAt DESC")
    suspend fun getAllBooksSnapshot(): List<BookEntity>

    @Query("SELECT COUNT(*) FROM books")
    suspend fun getBookCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBook(book: BookEntity): Long

    @Update
    suspend fun updateBook(book: BookEntity)

    @Query(
        "UPDATE books SET currentChapterIndex = :chapterIndex, currentPageIndex = :pageIndex, " +
            "progressPercent = :progressPercent, readingStatus = :status, lastReadAt = :lastReadAt " +
            "WHERE id = :bookId"
    )
    suspend fun updateReadingProgress(
        bookId: Long,
        chapterIndex: Int,
        pageIndex: Int,
        progressPercent: Float,
        status: ReadingStatus,
        lastReadAt: Long
    )

    @Query("UPDATE books SET totalReadingSeconds = totalReadingSeconds + :deltaSeconds WHERE id = :bookId")
    suspend fun addReadingSeconds(bookId: Long, deltaSeconds: Long)

    @Query("UPDATE books SET isFavorite = :favorite WHERE id = :bookId")
    suspend fun setFavorite(bookId: Long, favorite: Boolean)

    @Query("DELETE FROM books WHERE id = :bookId")
    suspend fun deleteBookById(bookId: Long)
}

@Dao
interface ShelfDao {
    @Query("SELECT * FROM shelves ORDER BY createdAt ASC")
    fun observeShelves(): Flow<List<ShelfEntity>>

    @Query("SELECT * FROM shelves ORDER BY createdAt ASC")
    suspend fun getAllShelvesSnapshot(): List<ShelfEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertShelf(shelf: ShelfEntity): Long

    @Query("DELETE FROM shelves WHERE id = :id")
    suspend fun deleteShelf(id: Long)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY chapterIndex ASC, pageIndex ASC, createdAt DESC")
    fun observeBookmarksForBook(bookId: Long): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks ORDER BY createdAt ASC")
    suspend fun getAllBookmarksSnapshot(): List<BookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: Long)
}

@Dao
interface HighlightDao {
    @Query("SELECT * FROM highlights WHERE bookId = :bookId ORDER BY chapterIndex ASC, blockIndex ASC, startChar ASC")
    fun observeHighlightsForBook(bookId: Long): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights ORDER BY createdAt DESC")
    fun observeAllHighlights(): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights ORDER BY createdAt ASC")
    suspend fun getAllHighlightsSnapshot(): List<HighlightEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHighlight(highlight: HighlightEntity): Long

    @Update
    suspend fun updateHighlight(highlight: HighlightEntity)

    @Query("DELETE FROM highlights WHERE id = :id")
    suspend fun deleteHighlightById(id: Long)
}

@Dao
interface PdfStrokeDao {
    @Query("SELECT * FROM pdf_strokes WHERE bookId = :bookId AND pageIndex = :pageIndex ORDER BY createdAt ASC")
    fun observeStrokesForPage(bookId: Long, pageIndex: Int): Flow<List<PdfStrokeEntity>>

    @Query("SELECT * FROM pdf_strokes WHERE bookId = :bookId ORDER BY pageIndex ASC, createdAt ASC")
    fun observeAllStrokesForBook(bookId: Long): Flow<List<PdfStrokeEntity>>

    @Query("SELECT * FROM pdf_strokes ORDER BY createdAt ASC")
    suspend fun getAllStrokesSnapshot(): List<PdfStrokeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStroke(stroke: PdfStrokeEntity): Long

    @Query("DELETE FROM pdf_strokes WHERE id = :id")
    suspend fun deleteStrokeById(id: Long)

    @Query("DELETE FROM pdf_strokes WHERE bookId = :bookId AND pageIndex = :pageIndex")
    suspend fun clearPageStrokes(bookId: Long, pageIndex: Int)
}

@Dao
interface ReadingSessionDao {
    @Query("SELECT * FROM reading_sessions ORDER BY startedAt DESC")
    fun observeAllSessions(): Flow<List<ReadingSessionEntity>>

    @Query("SELECT * FROM reading_sessions WHERE dateKey = :dateKey")
    fun observeSessionsForDate(dateKey: String): Flow<List<ReadingSessionEntity>>

    @Query("SELECT * FROM reading_sessions ORDER BY startedAt ASC")
    suspend fun getAllSessionsSnapshot(): List<ReadingSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ReadingSessionEntity): Long
}

@Dao
interface VocabDao {
    @Query("SELECT * FROM vocab_words ORDER BY createdAt DESC")
    fun observeAllVocab(): Flow<List<VocabWordEntity>>

    @Query("SELECT * FROM vocab_words WHERE LOWER(word) = LOWER(:word) LIMIT 1")
    suspend fun findWord(word: String): VocabWordEntity?

    @Query("SELECT * FROM vocab_words ORDER BY createdAt ASC")
    suspend fun getAllVocabSnapshot(): List<VocabWordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWord(word: VocabWordEntity): Long

    @Query("UPDATE vocab_words SET masteryLevel = :level WHERE id = :id")
    suspend fun updateMastery(id: Long, level: Int)

    @Query("DELETE FROM vocab_words WHERE id = :id")
    suspend fun deleteWordById(id: Long)
}
