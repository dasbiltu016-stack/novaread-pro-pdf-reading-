package com.example.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class TtsUiState(
    val isReady: Boolean = false,
    val isUnavailable: Boolean = false,
    val isPlaying: Boolean = false,
    val currentSentenceIndex: Int = 0,
    val totalSentences: Int = 0,
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val sleepTimerRemainingMinutes: Int? = null
)

class OfflineTtsManager(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(Dispatchers.Main)
    private var tts: TextToSpeech? = null
    private var sentences: List<String> = emptyList()
    private var onChapterFinished: (() -> Unit)? = null
    private var sleepTimerJob: Job? = null

    private val _state = MutableStateFlow(TtsUiState())
    val state: StateFlow<TtsUiState> = _state.asStateFlow()

    fun initialize(rate: Float = 1.0f, pitch: Float = 1.0f) {
        if (tts != null) return
        _state.update { it.copy(speechRate = rate, pitch = pitch) }
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.getDefault()
                tts?.setSpeechRate(rate)
                tts?.setPitch(pitch)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        val idx = utteranceId?.removePrefix("sent_")?.toIntOrNull() ?: return
                        _state.update { it.copy(currentSentenceIndex = idx, isPlaying = true) }
                    }

                    override fun onDone(utteranceId: String?) {
                        val idx = utteranceId?.removePrefix("sent_")?.toIntOrNull() ?: return
                        scope.launch {
                            if (!_state.value.isPlaying) return@launch
                            val next = idx + 1
                            if (next < sentences.size) {
                                speakSentence(next)
                            } else {
                                _state.update { it.copy(isPlaying = false, currentSentenceIndex = 0) }
                                onChapterFinished?.invoke()
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _state.update { it.copy(isPlaying = false) }
                    }
                })
                _state.update { it.copy(isReady = true, isUnavailable = false) }
            } else {
                _state.update { it.copy(isReady = false, isUnavailable = true) }
            }
        }
    }

    fun loadText(plainText: String, onFinished: () -> Unit) {
        onChapterFinished = onFinished
        sentences = splitIntoSentences(plainText)
        _state.update {
            it.copy(
                totalSentences = sentences.size,
                currentSentenceIndex = 0
            )
        }
    }

    fun playFrom(index: Int = _state.value.currentSentenceIndex) {
        if (!_state.value.isReady) initialize(_state.value.speechRate, _state.value.pitch)
        if (sentences.isEmpty()) return
        val safeIdx = index.coerceIn(0, sentences.lastIndex)
        _state.update { it.copy(isPlaying = true, currentSentenceIndex = safeIdx) }
        speakSentence(safeIdx)
    }

    fun pause() {
        tts?.stop()
        _state.update { it.copy(isPlaying = false) }
    }

    fun nextSentence() {
        val next = (_state.value.currentSentenceIndex + 1).coerceAtMost((sentences.size - 1).coerceAtLeast(0))
        if (_state.value.isPlaying) playFrom(next) else _state.update { it.copy(currentSentenceIndex = next) }
    }

    fun previousSentence() {
        val prev = (_state.value.currentSentenceIndex - 1).coerceAtLeast(0)
        if (_state.value.isPlaying) playFrom(prev) else _state.update { it.copy(currentSentenceIndex = prev) }
    }

    fun setRateAndPitch(rate: Float, pitch: Float) {
        tts?.setSpeechRate(rate)
        tts?.setPitch(pitch)
        _state.update { it.copy(speechRate = rate, pitch = pitch) }
        if (_state.value.isPlaying) {
            playFrom(_state.value.currentSentenceIndex)
        }
    }

    fun startSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _state.update { it.copy(sleepTimerRemainingMinutes = null) }
            return
        }
        _state.update { it.copy(sleepTimerRemainingMinutes = minutes) }
        sleepTimerJob = scope.launch {
            var remaining = minutes
            while (remaining > 0) {
                delay(60_000L)
                remaining--
                _state.update { it.copy(sleepTimerRemainingMinutes = if (remaining > 0) remaining else null) }
            }
            pause()
        }
    }

    fun shutdown() {
        sleepTimerJob?.cancel()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        _state.update { it.copy(isPlaying = false) }
    }

    private fun speakSentence(index: Int) {
        val text = sentences.getOrNull(index) ?: return
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sent_$index")
    }

    private fun splitIntoSentences(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }
}
