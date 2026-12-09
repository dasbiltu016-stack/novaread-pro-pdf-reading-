package com.example.ui.screens.reader

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DictionaryEntry
import com.example.data.local.OfflineDictionary
import com.example.data.local.ReaderPreferencesRepository
import com.example.data.local.entity.BookEntity
import com.example.data.local.entity.BookmarkEntity
import com.example.data.local.entity.HighlightEntity
import com.example.data.local.entity.PdfStrokeEntity
import com.example.data.local.entity.VocabWordEntity
import com.example.data.model.BookFormat
import com.example.data.model.HighlightColor
import com.example.data.model.HighlightStyle
import com.example.data.model.InkPoint
import com.example.data.model.ParsedBook
import com.example.data.model.PdfColorMode
import com.example.data.model.ReaderSettings
import com.example.data.model.SearchMatch
import com.example.data.parser.PdfDocumentEngine
import com.example.data.repository.ReaderRepository
import com.example.data.repository.VocabRepository
import com.example.tts.OfflineTtsManager
import com.example.tts.TtsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class ReaderUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val book: BookEntity? = null,
    val parsedBook: ParsedBook? = null,
    val settings: ReaderSettings = ReaderSettings(),
    val currentChapterIndex: Int = 0,
    val currentPageIndex: Int = 0,
    val pdfPageCount: Int = 0,
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val highlights: List<HighlightEntity> = emptyList(),
    val currentPdfStrokes: List<PdfStrokeEntity> = emptyList(),
    val showMenu: Boolean = false,
    val isAutoScrolling: Boolean = false,
    val isRsvpOpen: Boolean = false,
    val showTtsBar: Boolean = false,
    val ttsState: TtsUiState = TtsUiState(),
    val searchQuery: String = "",
    val searchResults: List<SearchMatch> = emptyList(),
    val showEyeCareBreakDialog: Boolean = false,
    val statusToast: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderViewModel(
    private val bookId: Long,
    application: Application,
    private val readerRepository: ReaderRepository,
    private val vocabRepository: VocabRepository,
    private val prefs: ReaderPreferencesRepository
) : ViewModel() {

    val ttsManager = OfflineTtsManager(application)
    private var pdfEngine: PdfDocumentEngine? = null

    private val internalState = MutableStateFlow(ReaderUiState())
    private val currentPdfPageFlow = MutableStateFlow(0)
    private var sessionSeconds = 0L
    private var pagesTurnedInSession = 0
    private var wordsReadInSession = 0
    private var timerJob: Job? = null
    private var lastEyeCarePromptMinute = 0L

    private val pdfStrokesFlow = currentPdfPageFlow.flatMapLatest { page ->
        readerRepository.observePdfStrokes(bookId, page)
    }

    private val dbCombinedFlow = combine(
        readerRepository.observeBook(bookId),
        readerRepository.observeBookmarks(bookId),
        readerRepository.observeHighlights(bookId),
        pdfStrokesFlow,
        prefs.settingsFlow
    ) { book, bookmarks, highlights, pdfStrokes, settings ->
        DbSnapshot(book, bookmarks, highlights, pdfStrokes, settings)
    }

    val uiState: StateFlow<ReaderUiState> = combine(
        internalState,
        dbCombinedFlow,
        ttsManager.state
    ) { state, db, tts ->
        state.copy(
            book = db.book,
            bookmarks = db.bookmarks,
            highlights = db.highlights,
            currentPdfStrokes = db.pdfStrokes,
            settings = db.settings,
            ttsState = tts
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ReaderUiState()
    )

    private data class DbSnapshot(
        val book: BookEntity?,
        val bookmarks: List<BookmarkEntity>,
        val highlights: List<HighlightEntity>,
        val pdfStrokes: List<PdfStrokeEntity>,
        val settings: ReaderSettings
    )

    init {
        loadBook()
        startReadingTimer()
    }

    private fun loadBook() {
        viewModelScope.launch {
            val entity = readerRepository.observeBook(bookId).filterNotNull().first()
            openParsedBook(entity)
        }
    }

    private suspend fun openParsedBook(book: BookEntity) {
        runCatching {
            if (book.format == BookFormat.PDF) {
                val engine = PdfDocumentEngine(File(book.filePath))
                pdfEngine = engine
                val count = engine.getPageCount().coerceAtLeast(1)
                val parsed = readerRepository.loadBookContent(book)
                val startPage = book.currentPageIndex.coerceIn(0, count - 1)
                currentPdfPageFlow.value = startPage
                internalState.update {
                    it.copy(
                        isLoading = false,
                        parsedBook = parsed,
                        pdfPageCount = count,
                        currentChapterIndex = 0,
                        currentPageIndex = startPage
                    )
                }
                prepareTtsForChapter(parsed, startPage)
                val s = uiState.value.settings
                ttsManager.initialize(s.ttsSpeechRate, s.ttsPitch)
            } else {
                val parsed = readerRepository.loadBookContent(book)
                val safeChapter = book.currentChapterIndex.coerceIn(0, (parsed.chapters.size - 1).coerceAtLeast(0))
                val safePage = book.currentPageIndex.coerceAtLeast(0)
                currentPdfPageFlow.value = safePage
                internalState.update {
                    it.copy(
                        isLoading = false,
                        parsedBook = parsed,
                        currentChapterIndex = safeChapter,
                        currentPageIndex = safePage
                    )
                }
                prepareTtsForChapter(parsed, safeChapter)
                val s = uiState.value.settings
                ttsManager.initialize(s.ttsSpeechRate, s.ttsPitch)
            }
        }.onFailure { err ->
            internalState.update {
                it.copy(isLoading = false, errorMessage = err.message ?: "Failed to open document")
            }
        }
    }

    private fun prepareTtsForChapter(parsed: ParsedBook, chapterIdx: Int) {
        val chapter = parsed.chapters.getOrNull(chapterIdx) ?: return
        val isPdf = uiState.value.book?.format == BookFormat.PDF
        ttsManager.loadText(chapter.plainText, chapterKey = (bookId.toInt() * 10000) + chapterIdx) {
            if (chapterIdx + 1 < parsed.chapters.size) {
                if (isPdf) {
                    updatePagePosition(0, chapterIdx + 1, uiState.value.pdfPageCount)
                } else {
                    goToChapter(chapterIdx + 1)
                }
                ttsManager.playFrom(0)
            }
        }
    }

    private fun startReadingTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                sessionSeconds++
                val mins = sessionSeconds / 60L
                if (uiState.value.settings.eyeCareReminderEnabled && mins > 0 && mins % 20L == 0L && mins != lastEyeCarePromptMinute) {
                    lastEyeCarePromptMinute = mins
                    internalState.update { it.copy(showEyeCareBreakDialog = true) }
                }
            }
        }
    }

    fun dismissEyeCareDialog() {
        internalState.update { it.copy(showEyeCareBreakDialog = false) }
    }

    suspend fun renderPdfPage(pageIndex: Int, widthPx: Int, autoCrop: Boolean): Bitmap? {
        return pdfEngine?.renderPage(pageIndex, widthPx, autoCrop)
    }

    fun toggleMenu() {
        internalState.update { it.copy(showMenu = !it.showMenu) }
    }

    fun hideMenu() {
        internalState.update { it.copy(showMenu = false) }
    }

    fun goToChapter(chapterIndex: Int, pageIndex: Int = 0) {
        val parsed = uiState.value.parsedBook ?: return
        val maxCh = (parsed.chapters.size - 1).coerceAtLeast(0)
        val safeCh = chapterIndex.coerceIn(0, maxCh)
        pagesTurnedInSession++
        wordsReadInSession += 180
        internalState.update {
            it.copy(currentChapterIndex = safeCh, currentPageIndex = pageIndex)
        }
        prepareTtsForChapter(parsed, safeCh)
        persistProgress(safeCh, pageIndex)
    }

    fun updatePagePosition(chapterIndex: Int, pageIndex: Int, totalPagesInChapter: Int) {
        val prevPage = internalState.value.currentPageIndex
        if (pageIndex != prevPage) {
            pagesTurnedInSession++
            wordsReadInSession += 190
        }
        currentPdfPageFlow.value = pageIndex
        internalState.update {
            it.copy(currentChapterIndex = chapterIndex, currentPageIndex = pageIndex)
        }
        if (uiState.value.book?.format == BookFormat.PDF) {
            uiState.value.parsedBook?.let { prepareTtsForChapter(it, pageIndex) }
        }
        persistProgress(chapterIndex, pageIndex, totalPagesInChapter)
    }

    private fun persistProgress(chapterIndex: Int, pageIndex: Int, totalPagesInChapter: Int = 1) {
        val book = uiState.value.book ?: return
        val progress = when (book.format) {
            BookFormat.PDF -> {
                val total = uiState.value.pdfPageCount.coerceAtLeast(1)
                ((pageIndex + 1).toFloat() / total) * 100f
            }
            BookFormat.CBZ -> {
                val total = (uiState.value.parsedBook?.imagePages?.size ?: 1).coerceAtLeast(1)
                ((pageIndex + 1).toFloat() / total) * 100f
            }
            else -> {
                val totalCh = (uiState.value.parsedBook?.chapters?.size ?: 1).coerceAtLeast(1)
                val chFraction = (pageIndex + 1).toFloat() / totalPagesInChapter.coerceAtLeast(1)
                (((chapterIndex + chFraction.coerceIn(0f, 1f)) / totalCh) * 100f)
            }
        }
        viewModelScope.launch {
            readerRepository.saveProgress(book.id, chapterIndex, pageIndex, progress)
        }
    }

    fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) {
        viewModelScope.launch {
            prefs.updateSettings(transform)
        }
    }

    fun toggleNightModeQuick() {
        val current = uiState.value.settings
        val nextTheme = if (current.themeId in listOf("midnight", "oled", "nordic", "amber")) "cream" else "midnight"
        updateSettings { it.copy(themeId = nextTheme, useCustomColors = false) }
    }

    fun cyclePdfColorMode() {
        val modes = PdfColorMode.entries
        val next = modes[(modes.indexOf(uiState.value.settings.pdfColorMode) + 1) % modes.size]
        updateSettings { it.copy(pdfColorMode = next) }
        showToast("PDF View: ${next.label}")
    }

    fun toggleAutoScroll() {
        internalState.update { it.copy(isAutoScrolling = !it.isAutoScrolling) }
    }

    fun stopAutoScroll() {
        internalState.update { it.copy(isAutoScrolling = false) }
    }

    fun openRsvpReader() {
        internalState.update { it.copy(isRsvpOpen = true, showMenu = false) }
    }

    fun closeRsvpReader() {
        internalState.update { it.copy(isRsvpOpen = false) }
    }

    fun toggleTtsPlayer() {
        val show = !internalState.value.showTtsBar
        internalState.update { it.copy(showTtsBar = show, showMenu = false) }
        if (show) {
            val s = uiState.value.settings
            ttsManager.initialize(s.ttsSpeechRate, s.ttsPitch)
            val targetIdx = if (uiState.value.book?.format == BookFormat.PDF) {
                uiState.value.currentPageIndex
            } else {
                uiState.value.currentChapterIndex
            }
            uiState.value.parsedBook?.let { prepareTtsForChapter(it, targetIdx) }
            if (!ttsManager.state.value.isPlaying && ttsManager.state.value.totalSentences > 0) {
                ttsManager.playFrom()
            }
        } else {
            ttsManager.pause()
        }
    }

    fun addQuickBookmark(label: String = "") {
        val book = uiState.value.book ?: return
        val chIdx = uiState.value.currentChapterIndex
        val pageIdx = uiState.value.currentPageIndex
        val chapterTitle = when (book.format) {
            BookFormat.PDF -> "Page ${pageIdx + 1}"
            BookFormat.CBZ -> "Page ${pageIdx + 1}"
            else -> uiState.value.parsedBook?.chapters?.getOrNull(chIdx)?.title ?: "Chapter ${chIdx + 1}"
        }
        val excerpt = uiState.value.parsedBook?.chapters?.getOrNull(chIdx)?.plainText?.take(120) ?: ""

        viewModelScope.launch {
            readerRepository.addBookmark(
                BookmarkEntity(
                    bookId = book.id,
                    chapterIndex = chIdx,
                    chapterTitle = chapterTitle,
                    pageIndex = pageIdx,
                    label = label.ifBlank { "$chapterTitle (p.${pageIdx + 1})" },
                    excerpt = excerpt
                )
            )
            showToast("Bookmark saved")
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { readerRepository.deleteBookmark(id) }
    }

    fun addHighlight(
        chapterIndex: Int,
        blockIndex: Int,
        text: String,
        color: HighlightColor,
        style: HighlightStyle,
        note: String
    ) {
        val book = uiState.value.book ?: return
        val chTitle = uiState.value.parsedBook?.chapters?.getOrNull(chapterIndex)?.title ?: "Section"
        viewModelScope.launch {
            readerRepository.addHighlight(
                HighlightEntity(
                    bookId = book.id,
                    chapterIndex = chapterIndex,
                    chapterTitle = chTitle,
                    blockIndex = blockIndex,
                    startChar = 0,
                    endChar = text.length,
                    selectedText = text,
                    note = note.trim(),
                    colorName = color.name,
                    styleName = style.name
                )
            )
            showToast("Highlight saved")
        }
    }

    fun deleteHighlight(id: Long) {
        viewModelScope.launch { readerRepository.deleteHighlight(id) }
    }

    fun savePdfInkStroke(
        pageIndex: Int,
        points: List<InkPoint>,
        colorHex: Long,
        strokeWidth: Float,
        isHighlighter: Boolean
    ) {
        if (points.size < 2) return
        val serialized = points.joinToString(";") { "${it.xNorm},${it.yNorm}" }
        viewModelScope.launch {
            readerRepository.addPdfStroke(
                PdfStrokeEntity(
                    bookId = bookId,
                    pageIndex = pageIndex,
                    colorHex = colorHex,
                    strokeWidth = strokeWidth,
                    isHighlighter = isHighlighter,
                    pointsSerialized = serialized
                )
            )
        }
    }

    fun undoLastPdfStroke() {
        val last = uiState.value.currentPdfStrokes.lastOrNull() ?: return
        viewModelScope.launch { readerRepository.deletePdfStroke(last.id) }
    }

    fun clearPdfPageStrokes(pageIndex: Int) {
        viewModelScope.launch { readerRepository.clearPdfPageStrokes(bookId, pageIndex) }
    }

    fun searchInBook(query: String) {
        val trimmed = query.trim()
        val parsed = uiState.value.parsedBook
        if (trimmed.length < 2 || parsed == null) {
            internalState.update { it.copy(searchQuery = query, searchResults = emptyList()) }
            return
        }
        viewModelScope.launch(Dispatchers.Default) {
            val matches = mutableListOf<SearchMatch>()
            val qLower = trimmed.lowercase()
            for (chapter in parsed.chapters) {
                for (block in chapter.blocks) {
                    val blockText = when (block) {
                        is com.example.data.model.TextBlock.Heading -> block.text
                        is com.example.data.model.TextBlock.Paragraph -> block.text
                        else -> ""
                    }
                    if (blockText.isEmpty()) continue
                    val idx = blockText.lowercase().indexOf(qLower)
                    if (idx >= 0) {
                        val bIdx = when (block) {
                            is com.example.data.model.TextBlock.Heading -> block.blockIndex
                            is com.example.data.model.TextBlock.Paragraph -> block.blockIndex
                            else -> 0
                        }
                        val snipStart = (idx - 35).coerceAtLeast(0)
                        val snipEnd = (idx + trimmed.length + 55).coerceAtMost(blockText.length)
                        val prefix = if (snipStart > 0) "…" else ""
                        val suffix = if (snipEnd < blockText.length) "…" else ""
                        val snippet = prefix + blockText.substring(snipStart, snipEnd) + suffix
                        matches += SearchMatch(
                            chapterIndex = chapter.index,
                            chapterTitle = chapter.title,
                            blockIndex = bIdx,
                            snippet = snippet,
                            matchStartInSnippet = (idx - snipStart) + prefix.length,
                            matchLength = trimmed.length
                        )
                        if (matches.size >= 80) break
                    }
                }
                if (matches.size >= 80) break
            }
            internalState.update { it.copy(searchQuery = query, searchResults = matches) }
        }
    }

    fun lookupWord(word: String): DictionaryEntry? = OfflineDictionary.lookup(word)

    fun saveWordToVocab(entry: DictionaryEntry, contextSentence: String) {
        val bookTitle = uiState.value.book?.title ?: ""
        viewModelScope.launch {
            vocabRepository.saveWord(
                VocabWordEntity(
                    word = entry.word.replaceFirstChar { it.uppercase() },
                    phonetic = entry.phonetic,
                    partOfSpeech = entry.partOfSpeech,
                    definition = entry.definition,
                    exampleSentence = contextSentence.take(180),
                    bookTitle = bookTitle
                )
            )
            showToast("Saved \"${entry.word}\" to Flashcards")
        }
    }

    fun showToast(msg: String) {
        internalState.update { it.copy(statusToast = msg) }
    }

    fun clearToast() {
        internalState.update { it.copy(statusToast = null) }
    }

    fun flushReadingSession() {
        val secs = sessionSeconds
        if (secs < 3) return
        val pages = pagesTurnedInSession
        val words = wordsReadInSession
        sessionSeconds = 0L
        pagesTurnedInSession = 0
        wordsReadInSession = 0
        viewModelScope.launch {
            readerRepository.recordReadingSession(bookId, secs, pages, words)
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        flushReadingSession()
        ttsManager.shutdown()
        pdfEngine?.close()
    }

    class Factory(
        private val bookId: Long,
        private val application: Application,
        private val readerRepository: ReaderRepository,
        private val vocabRepository: VocabRepository,
        private val prefs: ReaderPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ReaderViewModel(bookId, application, readerRepository, vocabRepository, prefs) as T
    }
}
