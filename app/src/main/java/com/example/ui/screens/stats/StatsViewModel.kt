package com.example.ui.screens.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ReaderPreferencesRepository
import com.example.data.local.entity.BookEntity
import com.example.data.local.entity.HighlightEntity
import com.example.data.model.ReadingStatus
import com.example.data.repository.StatsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DailyMinutesPoint(
    val dayLabel: String,
    val dateKey: String,
    val minutes: Int
)

data class HighlightDigestItem(
    val highlight: HighlightEntity,
    val bookTitle: String
)

data class StatsUiState(
    val todayMinutes: Int = 0,
    val dailyGoalMinutes: Int = 30,
    val currentStreakDays: Int = 0,
    val totalMinutesAllTime: Int = 0,
    val totalPagesTurned: Int = 0,
    val estimatedWpm: Int = 220,
    val booksFinished: Int = 0,
    val totalBooks: Int = 0,
    val totalHighlights: Int = 0,
    val last7Days: List<DailyMinutesPoint> = emptyList(),
    val recentHighlights: List<HighlightDigestItem> = emptyList()
)

class StatsViewModel(
    statsRepository: StatsRepository,
    prefs: ReaderPreferencesRepository
) : ViewModel() {

    val uiState: StateFlow<StatsUiState> = combine(
        statsRepository.allSessions,
        statsRepository.allBooks,
        statsRepository.allHighlights,
        prefs.settingsFlow
    ) { sessions, books, highlights, settings ->
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dayFormat = SimpleDateFormat("EEE", Locale.US)
        val todayKey = dateFormat.format(Date())

        val secondsByDate = sessions.groupBy { it.dateKey }
            .mapValues { (_, list) -> list.sumOf { it.durationSeconds } }

        val todayMinutes = ((secondsByDate[todayKey] ?: 0L) / 60L).toInt()
        val totalSeconds = sessions.sumOf { it.durationSeconds } + books.sumOf { it.totalReadingSeconds } / 2
        val totalMinutes = (sessions.sumOf { it.durationSeconds } / 60L).toInt()
        val totalPages = sessions.sumOf { it.pagesTurned }
        val totalWords = sessions.sumOf { it.wordsRead }
        val sessionSecs = sessions.sumOf { it.durationSeconds }
        val wpm = if (sessionSecs > 30 && totalWords > 20) {
            ((totalWords.toFloat() / sessionSecs) * 60f).toInt().coerceIn(120, 600)
        } else 220

        // Calculate last 7 days
        val cal = Calendar.getInstance()
        val last7 = (6 downTo 0).map { offset ->
            val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
            val key = dateFormat.format(c.time)
            val label = dayFormat.format(c.time).take(3)
            val mins = ((secondsByDate[key] ?: 0L) / 60L).toInt()
            DailyMinutesPoint(label, key, mins)
        }

        // Calculate streak
        var streak = 0
        val checkCal = Calendar.getInstance()
        while (true) {
            val k = dateFormat.format(checkCal.time)
            val secs = secondsByDate[k] ?: 0L
            if (secs >= 60L || (streak == 0 && k == todayKey && secs > 0L)) {
                streak++
                checkCal.add(Calendar.DAY_OF_YEAR, -1)
            } else if (streak == 0 && k == todayKey) {
                checkCal.add(Calendar.DAY_OF_YEAR, -1)
                val yesterdayKey = dateFormat.format(checkCal.time)
                if ((secondsByDate[yesterdayKey] ?: 0L) >= 60L) {
                    streak++
                    checkCal.add(Calendar.DAY_OF_YEAR, -1)
                } else break
            } else break
        }

        val bookTitles: Map<Long, String> = books.associate { it.id to it.title }
        val digest = highlights.take(30).map { hl ->
            HighlightDigestItem(hl, bookTitles[hl.bookId] ?: "Book")
        }

        StatsUiState(
            todayMinutes = todayMinutes,
            dailyGoalMinutes = settings.dailyGoalMinutes,
            currentStreakDays = streak,
            totalMinutesAllTime = totalMinutes.coerceAtLeast((totalSeconds / 60L).toInt()),
            totalPagesTurned = totalPages,
            estimatedWpm = wpm,
            booksFinished = books.count { it.readingStatus == ReadingStatus.FINISHED },
            totalBooks = books.size,
            totalHighlights = highlights.size,
            last7Days = last7,
            recentHighlights = digest
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StatsUiState()
    )

    fun buildHighlightsMarkdownExport(): String {
        val items = uiState.value.recentHighlights
        if (items.isEmpty()) return "# NovaRead Pro Highlights\n\nNo highlights saved yet."
        return buildString {
            appendLine("# NovaRead Pro — Reading Highlights & Notes")
            appendLine()
            items.groupBy { it.bookTitle }.forEach { (title, list) ->
                appendLine("## $title")
                appendLine()
                list.forEach { item ->
                    appendLine("> ${item.highlight.selectedText}")
                    if (item.highlight.note.isNotBlank()) {
                        appendLine("- **Note:** ${item.highlight.note}")
                    }
                    appendLine("- *Section:* ${item.highlight.chapterTitle}")
                    appendLine()
                }
            }
        }
    }

    class Factory(
        private val statsRepository: StatsRepository,
        private val prefs: ReaderPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            StatsViewModel(statsRepository, prefs) as T
    }
}
