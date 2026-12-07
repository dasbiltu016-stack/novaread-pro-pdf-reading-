package com.example

import android.app.Application
import com.example.data.local.NovaReadDatabase
import com.example.data.local.ReaderPreferencesRepository
import com.example.data.parser.BookImporter
import com.example.data.parser.SampleLibrarySeeder
import com.example.data.repository.LibraryRepository
import com.example.data.repository.ReaderRepository
import com.example.data.repository.StatsRepository
import com.example.data.repository.VocabRepository

import com.example.data.backup.BackupRestoreManager
import com.example.security.SecurityRepository

class AppContainer(application: Application) {
    val database: NovaReadDatabase = NovaReadDatabase.getInstance(application)
    val preferencesRepository = ReaderPreferencesRepository(application)
    val securityRepository = SecurityRepository(application)
    val bookImporter = BookImporter(application)
    val backupRestoreManager = BackupRestoreManager(
        context = application,
        database = database,
        booksDir = bookImporter.booksDir,
        coversDir = bookImporter.coversDir
    )
    private val seeder = SampleLibrarySeeder(
        importer = bookImporter,
        bookDao = database.bookDao(),
        shelfDao = database.shelfDao()
    )

    val libraryRepository = LibraryRepository(
        bookDao = database.bookDao(),
        shelfDao = database.shelfDao(),
        importer = bookImporter,
        seeder = seeder
    )

    val readerRepository = ReaderRepository(
        bookDao = database.bookDao(),
        bookmarkDao = database.bookmarkDao(),
        highlightDao = database.highlightDao(),
        pdfStrokeDao = database.pdfStrokeDao(),
        sessionDao = database.readingSessionDao(),
        importer = bookImporter
    )

    val statsRepository = StatsRepository(
        sessionDao = database.readingSessionDao(),
        bookDao = database.bookDao(),
        highlightDao = database.highlightDao()
    )

    val vocabRepository = VocabRepository(
        vocabDao = database.vocabDao()
    )
}

class NovaReadApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
