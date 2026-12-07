package com.example.ui.screens.vocab

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DictionaryEntry
import com.example.data.local.OfflineDictionary
import com.example.data.local.entity.VocabWordEntity
import com.example.data.repository.VocabRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VocabUiState(
    val savedWords: List<VocabWordEntity> = emptyList(),
    val dictionaryQuery: String = "",
    val dictionaryResults: List<DictionaryEntry> = OfflineDictionary.allWords()
)

class VocabViewModel(private val repository: VocabRepository) : ViewModel() {

    private val queryFlow = MutableStateFlow("")

    val uiState: StateFlow<VocabUiState> = combine(
        repository.allVocab,
        queryFlow
    ) { saved, query ->
        VocabUiState(
            savedWords = saved,
            dictionaryQuery = query,
            dictionaryResults = OfflineDictionary.searchPrefix(query)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VocabUiState()
    )

    fun updateQuery(q: String) {
        queryFlow.value = q
    }

    fun saveDictionaryEntry(entry: DictionaryEntry) {
        viewModelScope.launch {
            repository.saveWord(
                VocabWordEntity(
                    word = entry.word.replaceFirstChar { it.uppercase() },
                    phonetic = entry.phonetic,
                    partOfSpeech = entry.partOfSpeech,
                    definition = entry.definition,
                    exampleSentence = if (entry.synonyms.isNotEmpty()) "Synonyms: ${entry.synonyms.joinToString(", ")}" else "",
                    bookTitle = "Offline Lexicon"
                )
            )
        }
    }

    fun addCustomWord(word: String, definition: String, partOfSpeech: String, example: String) {
        if (word.isBlank() || definition.isBlank()) return
        viewModelScope.launch {
            repository.saveWord(
                VocabWordEntity(
                    word = word.trim(),
                    partOfSpeech = partOfSpeech.trim(),
                    definition = definition.trim(),
                    exampleSentence = example.trim(),
                    bookTitle = "Custom Entry"
                )
            )
        }
    }

    fun cycleMastery(word: VocabWordEntity) {
        viewModelScope.launch {
            val next = (word.masteryLevel + 1) % 3
            repository.updateMastery(word.id, next)
        }
    }

    fun deleteWord(id: Long) {
        viewModelScope.launch { repository.deleteWord(id) }
    }

    class Factory(private val repository: VocabRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            VocabViewModel(repository) as T
    }
}
