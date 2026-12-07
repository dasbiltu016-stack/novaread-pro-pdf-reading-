package com.example.ui.screens.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ReaderPreferencesRepository
import com.example.data.local.entity.BookEntity
import com.example.data.local.entity.ShelfEntity
import com.example.data.model.BookFormat
import com.example.data.model.ReadingStatus
import com.example.data.model.SortOption
import com.example.data.repository.LibraryRepository
import com.example.security.SecurityRepository
import com.example.security.SecuritySettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val books: List<BookEntity> = emptyList(),
    val filteredBooks: List<BookEntity> = emptyList(),
    val recentBook: BookEntity? = null,
    val shelves: List<ShelfEntity> = emptyList(),
    val selectedShelf: String = "All",
    val selectedFormat: BookFormat? = null,
    val favoritesOnly: Boolean = false,
    val searchQuery: String = "",
    val sortOption: SortOption = SortOption.LAST_READ,
    val isGridView: Boolean = true,
    val isImporting: Boolean = false,
    val statusMessage: String? = null,
    val securitySettings: SecuritySettings = SecuritySettings(),
    val unlockedShelves: Set<String> = emptySet(),
    val lockedOutShelves: Set<String> = emptySet()
)

private data class LibraryFilterParams(
    val selectedShelf: String = "All",
    val selectedFormat: BookFormat? = null,
    val favoritesOnly: Boolean = false,
    val searchQuery: String = "",
    val sortOption: SortOption = SortOption.LAST_READ,
    val isImporting: Boolean = false,
    val statusMessage: String? = null
)

class LibraryViewModel(
    private val repository: LibraryRepository,
    private val prefs: ReaderPreferencesRepository,
    private val securityRepository: SecurityRepository
) : ViewModel() {

    private val filterParams = MutableStateFlow(LibraryFilterParams())

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.allBooks,
        repository.shelves,
        prefs.isLibraryGridView,
        filterParams,
        combine(
            securityRepository.securitySettingsFlow,
            securityRepository.unlockedShelvesThisSession
        ) { sec, unlocked -> sec to unlocked }
    ) { books, shelves, isGrid, params, (security, unlockedShelves) ->
        val lockedOut = if (security.hasPin) {
            security.lockedShelves - unlockedShelves
        } else {
            emptySet()
        }

        val visibleBooks = books.filter { it.shelfName !in lockedOut }
        val recent = visibleBooks.firstOrNull { it.lastReadAt > 0L } ?: visibleBooks.firstOrNull()
        val filtered = visibleBooks
            .filter { book ->
                val matchesShelf = params.selectedShelf == "All" || book.shelfName == params.selectedShelf
                val matchesFormat = params.selectedFormat == null || book.format == params.selectedFormat
                val matchesFav = !params.favoritesOnly || book.isFavorite
                val q = params.searchQuery.trim().lowercase()
                val matchesQuery = q.isEmpty() ||
                    book.title.lowercase().contains(q) ||
                    book.author.lowercase().contains(q) ||
                    book.tags.lowercase().contains(q)
                matchesShelf && matchesFormat && matchesFav && matchesQuery
            }
            .let { list ->
                when (params.sortOption) {
                    SortOption.LAST_READ -> list.sortedWith(compareByDescending<BookEntity> { it.lastReadAt }.thenByDescending { it.addedAt })
                    SortOption.DATE_ADDED -> list.sortedByDescending { it.addedAt }
                    SortOption.TITLE -> list.sortedBy { it.title.lowercase() }
                    SortOption.AUTHOR -> list.sortedBy { it.author.lowercase() }
                    SortOption.PROGRESS -> list.sortedByDescending { it.progressPercent }
                }
            }

        LibraryUiState(
            books = visibleBooks,
            filteredBooks = filtered,
            recentBook = recent,
            shelves = shelves,
            selectedShelf = params.selectedShelf,
            selectedFormat = params.selectedFormat,
            favoritesOnly = params.favoritesOnly,
            searchQuery = params.searchQuery,
            sortOption = params.sortOption,
            isGridView = isGrid,
            isImporting = params.isImporting,
            statusMessage = params.statusMessage,
            securitySettings = security,
            unlockedShelves = unlockedShelves,
            lockedOutShelves = lockedOut
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureSampleLibrarySeeded()
        }
    }

    fun selectShelf(name: String) {
        filterParams.update { it.copy(selectedShelf = name, favoritesOnly = false) }
    }

    suspend fun verifyPin(pin: String): Boolean = securityRepository.verifyPin(pin)

    fun unlockShelfAndSelect(shelfName: String) {
        securityRepository.unlockShelf(shelfName)
        filterParams.update { it.copy(selectedShelf = shelfName, favoritesOnly = false) }
    }

    fun lockAllPrivateShelves() {
        securityRepository.lockAllShelvesNow()
        if (filterParams.value.selectedShelf in uiState.value.securitySettings.lockedShelves) {
            filterParams.update { it.copy(selectedShelf = "All") }
        }
        filterParams.update { it.copy(statusMessage = "Private shelves locked") }
    }

    fun toggleFavoritesFilter() {
        filterParams.update { it.copy(favoritesOnly = !it.favoritesOnly) }
    }

    fun selectFormatFilter(format: BookFormat?) {
        filterParams.update { it.copy(selectedFormat = if (it.selectedFormat == format) null else format) }
    }

    fun updateSearchQuery(query: String) {
        filterParams.update { it.copy(searchQuery = query) }
    }

    fun updateSort(option: SortOption) {
        filterParams.update { it.copy(sortOption = option) }
    }

    fun toggleViewMode() {
        viewModelScope.launch {
            prefs.setLibraryGridView(!uiState.value.isGridView)
        }
    }

    fun importDocuments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            filterParams.update { it.copy(isImporting = true) }
            val shelf = if (filterParams.value.selectedShelf == "All") "General" else filterParams.value.selectedShelf
            var importedCount = 0
            var failedCount = 0
            for (uri in uris) {
                val res = repository.importUri(uri, shelf)
                if (res.isSuccess) importedCount++ else failedCount++
            }
            val msg = when {
                importedCount > 0 && failedCount == 0 -> "Imported $importedCount book${if (importedCount > 1) "s" else ""}"
                importedCount > 0 -> "Imported $importedCount book(s), $failedCount failed"
                else -> "Could not import selected file(s)"
            }
            filterParams.update { it.copy(isImporting = false, statusMessage = msg) }
        }
    }

    fun toggleFavorite(book: BookEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(book.id, !book.isFavorite)
        }
    }

    fun updateBookMetadata(
        book: BookEntity,
        newTitle: String,
        newAuthor: String,
        newShelf: String,
        newStatus: ReadingStatus,
        newTags: String
    ) {
        viewModelScope.launch {
            repository.updateBook(
                book.copy(
                    title = newTitle.trim().ifEmpty { book.title },
                    author = newAuthor.trim().ifEmpty { book.author },
                    shelfName = newShelf.trim().ifEmpty { "General" },
                    readingStatus = newStatus,
                    tags = newTags.trim(),
                    progressPercent = if (newStatus == ReadingStatus.FINISHED) 100f else if (newStatus == ReadingStatus.UNREAD) 0f else book.progressPercent
                )
            )
            filterParams.update { it.copy(statusMessage = "Book details updated") }
        }
    }

    fun deleteBook(book: BookEntity) {
        viewModelScope.launch {
            repository.deleteBook(book)
            filterParams.update { it.copy(statusMessage = "Removed \"${book.title}\"") }
        }
    }

    fun createShelf(name: String) {
        viewModelScope.launch {
            repository.createShelf(name)
            filterParams.update { it.copy(statusMessage = "Created shelf \"$name\"") }
        }
    }

    fun clearMessage() {
        filterParams.update { it.copy(statusMessage = null) }
    }

    class Factory(
        private val repository: LibraryRepository,
        private val prefs: ReaderPreferencesRepository,
        private val securityRepository: SecurityRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            LibraryViewModel(repository, prefs, securityRepository) as T
    }
}
