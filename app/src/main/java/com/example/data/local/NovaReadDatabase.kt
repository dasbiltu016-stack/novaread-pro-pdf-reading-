package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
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
import com.example.data.model.BookFormat
import com.example.data.model.ReadingStatus

class NovaReadTypeConverters {
    @TypeConverter
    fun fromBookFormat(value: BookFormat): String = value.name

    @TypeConverter
    fun toBookFormat(value: String): BookFormat =
        runCatching { BookFormat.valueOf(value) }.getOrDefault(BookFormat.TXT)

    @TypeConverter
    fun fromReadingStatus(value: ReadingStatus): String = value.name

    @TypeConverter
    fun toReadingStatus(value: String): ReadingStatus =
        runCatching { ReadingStatus.valueOf(value) }.getOrDefault(ReadingStatus.UNREAD)
}

@Database(
    entities = [
        BookEntity::class,
        ShelfEntity::class,
        BookmarkEntity::class,
        HighlightEntity::class,
        PdfStrokeEntity::class,
        ReadingSessionEntity::class,
        VocabWordEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(NovaReadTypeConverters::class)
abstract class NovaReadDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun shelfDao(): ShelfDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun highlightDao(): HighlightDao
    abstract fun pdfStrokeDao(): PdfStrokeDao
    abstract fun readingSessionDao(): ReadingSessionDao
    abstract fun vocabDao(): VocabDao

    companion object {
        @Volatile
        private var INSTANCE: NovaReadDatabase? = null

        fun getInstance(context: Context): NovaReadDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NovaReadDatabase::class.java,
                    "novaread_pro.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
