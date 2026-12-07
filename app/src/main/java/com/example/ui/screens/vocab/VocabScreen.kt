package com.example.ui.screens.vocab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.entity.VocabWordEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabScreen(
    viewModel: VocabViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var flashcardIndex by remember { mutableIntStateOf(0) }
    var flashcardRevealed by remember { mutableStateOf(false) }
    var practiceMode by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Lexicon & Flashcards", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${state.savedWords.size} saved words • Offline Dictionary",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (selectedTab == 0 && state.savedWords.isNotEmpty()) {
                        TextButton(onClick = {
                            practiceMode = !practiceMode
                            flashcardIndex = 0
                            flashcardRevealed = false
                        }) {
                            Icon(Icons.Default.School, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(if (practiceMode) "List" else "Practice")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("add_vocab_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add vocabulary word")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Saved Deck (${state.savedWords.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Offline Dictionary") }
                )
            }

            if (selectedTab == 0) {
                if (state.savedWords.isEmpty()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp)
                    ) {
                        Text("Build Your Reading Lexicon", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Look up unfamiliar words while reading or browse the Offline Dictionary tab to save words to your flashcard deck.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { selectedTab = 1 }) {
                            Text("Browse Offline Dictionary")
                        }
                    }
                } else if (practiceMode) {
                    val safeIdx = flashcardIndex.coerceIn(0, state.savedWords.lastIndex)
                    val word = state.savedWords[safeIdx]
                    FlashcardPracticePane(
                        word = word,
                        index = safeIdx,
                        total = state.savedWords.size,
                        revealed = flashcardRevealed,
                        onReveal = { flashcardRevealed = !flashcardRevealed },
                        onNext = {
                            flashcardIndex = (safeIdx + 1) % state.savedWords.size
                            flashcardRevealed = false
                        },
                        onToggleMastered = { viewModel.cycleMastery(word) }
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(state.savedWords, key = { it.id }) { word ->
                            SavedWordCard(
                                word = word,
                                onCycleMastery = { viewModel.cycleMastery(word) },
                                onDelete = { viewModel.deleteWord(word.id) }
                            )
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = state.dictionaryQuery,
                    onValueChange = viewModel::updateQuery,
                    placeholder = { Text("Search offline English lexicon...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                )
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.dictionaryResults, key = { it.word }) { entry ->
                        val alreadySaved = state.savedWords.any { it.word.equals(entry.word, ignoreCase = true) }
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = entry.word.replaceFirstChar { it.uppercase() },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "${entry.phonetic} • ${entry.partOfSpeech}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(entry.definition, style = MaterialTheme.typography.bodyMedium)
                                    if (entry.synonyms.isNotEmpty()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "Synonyms: ${entry.synonyms.joinToString(", ")}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { if (!alreadySaved) viewModel.saveDictionaryEntry(entry) }
                                ) {
                                    Icon(
                                        imageVector = if (alreadySaved) Icons.Default.CheckCircle else Icons.Default.BookmarkAdd,
                                        contentDescription = if (alreadySaved) "Saved" else "Save to flashcards",
                                        tint = if (alreadySaved) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddVocabDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { w, d, pos, ex ->
                viewModel.addCustomWord(w, d, pos, ex)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun SavedWordCard(
    word: VocabWordEntity,
    onCycleMastery: () -> Unit,
    onDelete: () -> Unit
) {
    val masteryLabel = when (word.masteryLevel) {
        2 -> "Mastered"
        1 -> "Learning"
        else -> "New"
    }
    val masteryColor = when (word.masteryLevel) {
        2 -> MaterialTheme.colorScheme.tertiaryContainer
        1 -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(word.word, style = MaterialTheme.typography.titleLarge)
                    if (word.phonetic.isNotBlank() || word.partOfSpeech.isNotBlank()) {
                        Text(
                            text = listOf(word.phonetic, word.partOfSpeech).filter { it.isNotBlank() }.joinToString(" • "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = masteryColor,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.clickable(onClick = onCycleMastery)
                    ) {
                        Text(
                            text = masteryLabel,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove word")
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(word.definition, style = MaterialTheme.typography.bodyMedium)
            if (word.exampleSentence.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = word.exampleSentence,
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FlashcardPracticePane(
    word: VocabWordEntity,
    index: Int,
    total: Int,
    revealed: Boolean,
    onReveal: () -> Unit,
    onNext: () -> Unit,
    onToggleMastered: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Text("Card ${index + 1} of $total", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onReveal)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp)
            ) {
                Text(word.word, style = MaterialTheme.typography.displaySmall)
                if (word.phonetic.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(word.phonetic, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.secondary)
                }
                Spacer(Modifier.height(18.dp))
                AnimatedVisibility(visible = revealed) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(word.definition, style = MaterialTheme.typography.bodyLarge)
                        if (word.exampleSentence.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = word.exampleSentence,
                                style = MaterialTheme.typography.bodyMedium,
                                fontStyle = FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (!revealed) {
                    Text(
                        text = "Tap card to reveal definition",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onToggleMastered) {
                Text(
                    when (word.masteryLevel) {
                        2 -> "Mastered ✓"
                        1 -> "Mark Mastered"
                        else -> "Mark Learning"
                    }
                )
            }
            Button(onClick = onNext) {
                Text("Next Card")
            }
        }
    }
}

@Composable
private fun AddVocabDialog(
    onDismiss: () -> Unit,
    onAdd: (word: String, def: String, pos: String, ex: String) -> Unit
) {
    var word by remember { mutableStateOf("") }
    var pos by remember { mutableStateOf("noun") }
    var def by remember { mutableStateOf("") }
    var ex by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Flashcard") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = word, onValueChange = { word = it }, label = { Text("Word") }, singleLine = true)
                OutlinedTextField(value = pos, onValueChange = { pos = it }, label = { Text("Part of speech") }, singleLine = true)
                OutlinedTextField(value = def, onValueChange = { def = it }, label = { Text("Definition") }, maxLines = 3)
                OutlinedTextField(value = ex, onValueChange = { ex = it }, label = { Text("Context / Note (optional)") }, maxLines = 2)
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(word, def, pos, ex) },
                enabled = word.isNotBlank() && def.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
