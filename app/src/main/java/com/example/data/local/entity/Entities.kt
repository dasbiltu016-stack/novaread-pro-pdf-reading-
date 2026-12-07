package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.BookFormat
import com.example.data.model.ReadingStatus

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val author: String = "Unknown Author",
    val description: String = "",
    val format: BookFormat,
    val filePath: String,
    val coverPath: String? = null,
    val fileSizeBytes: Long = 0L,
    val totalChapters: Int = 1,
    val currentChapterIndex: Int = 0,
    val currentPageIndex: Int = 0,
    val progressPercent: Float = 0f,
    val isFavorite: Boolean = false,
    val readingStatus: ReadingStatus = ReadingStatus.UNREAD,
    val shelfName: String = "General",
    val tags: String = "",
    val wordCount: Int = 0,
    val lastReadAt: Long = 0L,
    val addedAt: Long = System.currentTimeMillis(),
    val totalReadingSeconds: Long = 0L,
    val isBundledSample: Boolean = false
)

@Entity(tableName = "shelves")
data class ShelfEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val accentHex: Long = 0xFFE8B86D,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId")]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val chapterIndex: Int,
    val chapterTitle: String,
    val pageIndex: Int,
    val label: String,
    val excerpt: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "highlights",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId")]
)
data class HighlightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val chapterIndex: Int,
    val chapterTitle: String,
    val blockIndex: Int,
    val startChar: Int,
    val endChar: Int,
    val selectedText: String,
    val note: String = "",
    val colorName: String = "SOLAR_YELLOW",
    val styleName: String = "BACKGROUND",
    val pdfPage: Int = -1,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "pdf_strokes",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId"), Index("pageIndex")]
)
data class PdfStrokeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val pageIndex: Int,
    val colorHex: Long,
    val strokeWidth: Float,
    val isHighlighter: Boolean,
    val pointsSerialized: String, // "x1,y1;x2,y2;..."
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "reading_sessions",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId"), Index("dateKey")]
)
data class ReadingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val dateKey: String, // YYYY-MM-DD
    val durationSeconds: Long,
    val pagesTurned: Int,
    val wordsRead: Int,
    val startedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "vocab_words")
data class VocabWordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val word: String,
    val phonetic: String = "",
    val partOfSpeech: String = "",
    val definition: String,
    val exampleSentence: String = "",
    val bookTitle: String = "",
    val masteryLevel: Int = 0, // 0 = New, 1 = Learning, 2 = Mastered
    val createdAt: Long = System.currentTimeMillis()
)
