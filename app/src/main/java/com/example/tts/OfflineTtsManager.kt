package com.example.tts

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class TtsUiState(
    val isReady: Boolean = false,
    val isInitializing: Boolean = false,
    val isUnavailable: Boolean = false,
    val isPlaying: Boolean = false,
    val currentSentenceIndex: Int = 0,
    val totalSentences: Int = 0,
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val sleepTimerRemainingMinutes: Int? = null,
    val errorMessage: String? = null
)

class OfflineTtsManager(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val speechAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS || focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            mainHandler.post { pause() }
        }
    }

    private val audioFocusRequest: AudioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(speechAudioAttributes)
        .setAcceptsDelayedFocusGain(true)
        .setOnAudioFocusChangeListener(audioFocusListener)
        .build()

    private var tts: TextToSpeech? = null
    private var activeInitToken = 0
    private var sentences: List<String> = emptyList()
    private var onChapterFinished: (() -> Unit)? = null
    private var sleepTimerJob: Job? = null
    private var pendingPlayIndex: Int? = null
    private var loadedTextSignature: Int? = null

    private val _state = MutableStateFlow(TtsUiState())
    val state: StateFlow<TtsUiState> = _state.asStateFlow()

    fun initialize(rate: Float = _state.value.speechRate, pitch: Float = _state.value.pitch) {
        _state.update { it.copy(speechRate = rate, pitch = pitch) }
        if (_state.value.isReady && tts != null) return
        if (_state.value.isInitializing) return

        val candidates = discoverCandidateEngines()
        tryInitializeNextEngine(candidates, index = 0)
    }

    fun retryInitialize() {
        shutdown()
        val candidates = discoverCandidateEngines()
        tryInitializeNextEngine(candidates, index = 0)
    }

    private fun discoverCandidateEngines(): List<String?> {
        val discovered = runCatching {
            val intent = Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE)
            appContext.packageManager.queryIntentServices(intent, 0)
                .mapNotNull { it.serviceInfo?.packageName }
                .distinct()
        }.getOrDefault(emptyList())

        val ordered = mutableListOf<String?>(null) // null = system default TTS engine
        val preferred = listOf("com.google.android.tts", "com.samsung.SMT")
        preferred.forEach { pkg ->
            if (pkg in discovered || pkg == "com.google.android.tts") {
                if (!ordered.contains(pkg)) ordered += pkg
            }
        }
        discovered.forEach { pkg ->
            if (!ordered.contains(pkg)) ordered += pkg
        }
        return ordered
    }

    private fun tryInitializeNextEngine(candidates: List<String?>, index: Int) {
        if (index >= candidates.size) {
            tts = null
            pendingPlayIndex = null
            _state.update {
                it.copy(
                    isReady = false,
                    isInitializing = false,
                    isUnavailable = true,
                    isPlaying = false,
                    errorMessage = "No offline TTS voice engine active"
                )
            }
            return
        }

        val enginePackage = candidates[index]
        val token = ++activeInitToken
        _state.update { it.copy(isInitializing = true, isUnavailable = false, errorMessage = null) }

        var localEngine: TextToSpeech? = null
        val listener = TextToSpeech.OnInitListener { status ->
            // Always post so localEngine assignment has completed even if constructor invokes onInit synchronously
            mainHandler.post {
                if (token != activeInitToken) {
                    runCatching { localEngine?.shutdown() }
                    return@post
                }
                val engine = localEngine
                if (status == TextToSpeech.SUCCESS && engine != null) {
                    configureInitializedEngine(engine)
                } else {
                    runCatching { engine?.shutdown() }
                    if (tts === engine) tts = null
                    tryInitializeNextEngine(candidates, index + 1)
                }
            }
        }

        localEngine = runCatching {
            if (enginePackage == null) {
                TextToSpeech(appContext, listener)
            } else {
                TextToSpeech(appContext, listener, enginePackage)
            }
        }.getOrNull()

        if (localEngine == null) {
            tryInitializeNextEngine(candidates, index + 1)
        } else {
            tts = localEngine
        }
    }

    private fun configureInitializedEngine(engine: TextToSpeech) {
        engine.setAudioAttributes(speechAudioAttributes)
        selectBestLanguage(engine)
        engine.setSpeechRate(_state.value.speechRate)
        engine.setPitch(_state.value.pitch)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val idx = utteranceId?.removePrefix("sent_")?.toIntOrNull() ?: return
                mainHandler.post {
                    _state.update {
                        it.copy(
                            currentSentenceIndex = idx,
                            isPlaying = true,
                            errorMessage = null
                        )
                    }
                }
            }

            override fun onDone(utteranceId: String?) {
                val idx = utteranceId?.removePrefix("sent_")?.toIntOrNull() ?: return
                mainHandler.post {
                    if (!_state.value.isPlaying) return@post
                    val next = idx + 1
                    if (next < sentences.size) {
                        speakSentence(next)
                    } else {
                        abandonAudioFocus()
                        _state.update { it.copy(isPlaying = false, currentSentenceIndex = 0) }
                        onChapterFinished?.invoke()
                    }
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post {
                    abandonAudioFocus()
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            errorMessage = "TTS audio error ($errorCode)"
                        )
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    abandonAudioFocus()
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            errorMessage = "TTS playback error"
                        )
                    }
                }
            }
        })

        tts = engine
        _state.update {
            it.copy(
                isReady = true,
                isInitializing = false,
                isUnavailable = false,
                errorMessage = null
            )
        }

        val pending = pendingPlayIndex
        pendingPlayIndex = null
        if (pending != null) {
            playFrom(pending)
        }
    }

    private fun selectBestLanguage(engine: TextToSpeech) {
        val candidates = listOfNotNull(
            Locale.getDefault(),
            Locale.US,
            Locale.ENGLISH,
            runCatching { engine.defaultVoice?.locale }.getOrNull()
        )
        for (locale in candidates) {
            val result = runCatching { engine.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (result >= TextToSpeech.LANG_AVAILABLE) {
                return
            }
        }
    }

    fun loadText(plainText: String, chapterKey: Int? = null, onFinished: () -> Unit) {
        onChapterFinished = onFinished
        if (chapterKey != null && loadedTextSignature == chapterKey && sentences.isNotEmpty()) {
            return
        }
        if (_state.value.isPlaying) {
            pendingPlayIndex = null
            runCatching { tts?.stop() }
            abandonAudioFocus()
        }
        loadedTextSignature = chapterKey
        sentences = splitIntoSentences(plainText)
        _state.update {
            it.copy(
                isPlaying = false,
                totalSentences = sentences.size,
                currentSentenceIndex = 0,
                errorMessage = null
            )
        }
    }

    fun playFrom(index: Int = _state.value.currentSentenceIndex) {
        if (sentences.isEmpty()) {
            _state.update { it.copy(isPlaying = false, errorMessage = "No readable text in this section") }
            return
        }
        val safeIdx = index.coerceIn(0, sentences.lastIndex)
        if (!_state.value.isReady || tts == null) {
            pendingPlayIndex = safeIdx
            _state.update {
                it.copy(
                    isPlaying = true,
                    isUnavailable = false,
                    currentSentenceIndex = safeIdx,
                    errorMessage = null
                )
            }
            if (!_state.value.isInitializing) {
                val candidates = discoverCandidateEngines()
                tryInitializeNextEngine(candidates, index = 0)
            }
            return
        }

        requestAudioFocus()
        _state.update { it.copy(isPlaying = true, currentSentenceIndex = safeIdx, errorMessage = null) }
        speakSentence(safeIdx)
    }

    fun pause() {
        pendingPlayIndex = null
        runCatching { tts?.stop() }
        abandonAudioFocus()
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
        runCatching {
            tts?.setSpeechRate(rate)
            tts?.setPitch(pitch)
        }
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
        activeInitToken++
        sleepTimerJob?.cancel()
        pendingPlayIndex = null
        abandonAudioFocus()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        _state.update { it.copy(isPlaying = false, isReady = false, isInitializing = false) }
    }

    private fun speakSentence(index: Int) {
        val engine = tts ?: return
        val text = sentences.getOrNull(index) ?: return
        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        val result = runCatching {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "sent_$index")
        }.getOrDefault(TextToSpeech.ERROR)

        if (result == TextToSpeech.ERROR) {
            abandonAudioFocus()
            _state.update {
                it.copy(
                    isPlaying = false,
                    errorMessage = "Unable to play audio on this device TTS engine"
                )
            }
        }
    }

    private fun requestAudioFocus() {
        runCatching { audioManager?.requestAudioFocus(audioFocusRequest) }
    }

    private fun abandonAudioFocus() {
        runCatching { audioManager?.abandonAudioFocusRequest(audioFocusRequest) }
    }

    private fun splitIntoSentences(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val maxLen = TextToSpeech.getMaxSpeechInputLength().coerceIn(500, 3200)
        val initial = raw.split(Regex("(?<=[.!?])\\s+|\\n{2,}"))
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }

        val result = mutableListOf<String>()
        for (chunk in initial) {
            if (chunk.length <= maxLen) {
                result += chunk
            } else {
                var start = 0
                while (start < chunk.length) {
                    var end = (start + maxLen).coerceAtMost(chunk.length)
                    if (end < chunk.length) {
                        val lastSpace = chunk.lastIndexOf(' ', end)
                        if (lastSpace > start + 100) end = lastSpace
                    }
                    val part = chunk.substring(start, end).trim()
                    if (part.isNotEmpty()) result += part
                    start = end
                }
            }
        }
        return result
    }

    companion object {
        fun openDeviceTtsSettings(context: Context) {
            val ttsIntent = Intent("com.android.settings.TTS_SETTINGS").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(ttsIntent) }.onFailure {
                val fallback = Intent(android.provider.Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(fallback) }
            }
        }
    }
}
