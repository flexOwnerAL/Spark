package dev.omma.md3agent.voice

import android.speech.SpeechRecognizer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.omma.md3agent.R
import dev.omma.md3agent.data.settings.RecognitionEngine
import dev.omma.md3agent.data.settings.SettingsRepository
import dev.omma.md3agent.llm.ProviderException
import dev.omma.md3agent.llm.TranscriptionClient
import dev.omma.md3agent.ui.text.UiText
import dev.omma.md3agent.voice.local.LocalDictation
import dev.omma.md3agent.voice.local.LocalSpeech
import dev.omma.md3agent.voice.local.MicrophoneUnavailableException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

sealed interface DictationState {
    data object Idle : DictationState

    data class Recording(val liveText: String? = null) : DictationState

    data object Transcribing : DictationState

    data class Failed(val message: UiText) : DictationState
}

class DictationViewModel(
    private val recorder: VoiceRecorder,
    private val transcriber: TranscriptionClient,
    private val settings: SettingsRepository,
    private val local: LocalSpeech? = null,
    private val recognizer: SystemSpeechRecognizer? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    /** Spark call sites that only wire the system recognizer. */
    constructor(
        recorder: VoiceRecorder,
        transcriber: TranscriptionClient,
        settings: SettingsRepository,
        recognizer: SystemSpeechRecognizer,
    ) : this(recorder, transcriber, settings, local = null, recognizer = recognizer)

    private val _state = MutableStateFlow<DictationState>(DictationState.Idle)
    private val _levels = MutableStateFlow<List<Float>>(emptyList())
    private val _elapsedMs = MutableStateFlow(0L)
    private val _transcripts = Channel<String>(Channel.BUFFERED)
    private var job: Job? = null
    private var localSession: LocalDictation? = null
    private var systemResult: CompletableDeferred<String>? = null
    @Volatile private var systemLevel = 0f
    private var starting = false

    val state: StateFlow<DictationState> = _state.asStateFlow()

    val levels: StateFlow<List<Float>> = _levels.asStateFlow()

    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    val transcripts: Flow<String> = _transcripts.receiveAsFlow()

    fun start() {
        if (starting || _state.value is DictationState.Recording || _state.value is DictationState.Transcribing) return
        starting = true
        job = viewModelScope.launch {
            try {
                val voice = settings.current().voice
                when {
                    // Spark's system-recognizer engine wins when wired and chosen;
                    // without a recognizer this falls through to local/cloud.
                    voice.recognitionEngine == RecognitionEngine.SYSTEM && recognizer != null -> startSystem(voice.language)
                    voice.usesLocalRecognition -> startLocal(voice.language)
                    else -> startCloud()
                }
            } finally {
                starting = false
            }
        }
    }

    private suspend fun startSystem(language: String) {
        val engine = recognizer ?: return startCloud()
        systemLevel = 0f
        val deferred = CompletableDeferred<String>()
        systemResult = deferred
        engine.start(
            language = language,
            onRms = { rms -> systemLevel = ((rms + 60f) / 60f).coerceIn(0f, 1f) },
            onResult = { text -> deferred.complete(text.orEmpty()) },
            onError = { code -> deferred.completeExceptionally(SystemSpeechException(code)) },
        )
        trackRecording(startedAt = clock(), level = { systemLevel }, liveText = { null })
    }

    private suspend fun startCloud() {
        try {
            recorder.start()
        } catch (e: IOException) {
            _state.value = DictationState.Failed(UiText.Resource(R.string.dictation_error_microphone_unavailable))
            return
        }
        trackRecording(startedAt = clock(), level = recorder::level, liveText = { null })
    }

    private suspend fun startLocal(language: String) {
        val noModel = DictationState.Failed(UiText.Resource(R.string.dictation_error_no_local_model))
        val engine = local ?: run {
            _state.value = noModel
            return
        }
        val route = engine.route(language)
        if (route == null) {
            _state.value = noModel
            return
        }
        val session = try {
            engine.begin(route)
        } catch (e: MicrophoneUnavailableException) {
            _state.value = DictationState.Failed(UiText.Resource(R.string.dictation_error_microphone_unavailable))
            return
        } catch (e: IOException) {
            _state.value = DictationState.Failed(
                UiText.Resource(R.string.dictation_error_local_failed, listOf(e.message ?: e.javaClass.simpleName)),
            )
            return
        }
        if (!currentCoroutineContext().isActive) {
            session.cancel()
            return
        }
        localSession = session
        trackRecording(startedAt = clock(), level = session::level, liveText = session::liveText)
    }

    fun finish() {
        if (_state.value !is DictationState.Recording) return
        job?.cancel()
        resetLiveLevels()
        if (systemResult != null) finishSystem() else localSession?.let { finishLocal(it) } ?: finishCloud()
    }

    private fun finishSystem() {
        val deferred = systemResult
        recognizer?.stop()
        _state.value = DictationState.Transcribing
        job = viewModelScope.launch {
            try {
                val text = withTimeout(RESULT_TIMEOUT_MS) { deferred?.await().orEmpty() }
                if (text.isNotBlank()) _transcripts.send(text)
                _state.value = if (text.isBlank()) DictationState.Failed(UiText.Resource(R.string.dictation_error_no_speech)) else DictationState.Idle
            } catch (e: SystemSpeechException) {
                _state.value = DictationState.Failed(systemError(e.code))
            } catch (e: TimeoutCancellationException) {
                _state.value = DictationState.Failed(UiText.Resource(R.string.dictation_error_no_speech))
            } catch (e: CancellationException) {
                _state.value = DictationState.Idle
            } finally {
                systemResult = null
            }
        }
    }

    private fun systemError(code: Int): UiText = when (code) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> UiText.Resource(R.string.dictation_error_microphone_denied)
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> UiText.Resource(R.string.dictation_error_no_speech)
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
        SpeechRecognizer.ERROR_SERVER,
        SpeechRecognizer.ERROR_NETWORK -> UiText.Resource(R.string.dictation_error_recognizer_unavailable)
        else -> UiText.Resource(R.string.dictation_error_transcription_failed)
    }

    private fun finishLocal(session: LocalDictation) {
        _state.value = DictationState.Transcribing
        job = viewModelScope.launch {
            val text = try {
                session.stop()
            } finally {
                localSession = null
            }
            if (text.isNotEmpty()) _transcripts.send(text)
            _state.value = if (text.isEmpty()) DictationState.Failed(UiText.Resource(R.string.dictation_error_no_speech)) else DictationState.Idle
        }
    }

    private fun finishCloud() {
        val audio = try {
            recorder.stop()
        } catch (e: RecordingTooShortException) {
            _state.value = DictationState.Failed(UiText.Resource(R.string.dictation_error_too_short))
            return
        } catch (e: IOException) {
            _state.value = DictationState.Failed(UiText.Resource(R.string.dictation_error_recording_failed))
            return
        }
        _state.value = DictationState.Transcribing
        job = viewModelScope.launch {
            try {
                val text = transcribe(audio)
                if (text.isNotEmpty()) _transcripts.send(text)
                _state.value = if (text.isEmpty()) DictationState.Failed(UiText.Resource(R.string.dictation_error_no_speech)) else DictationState.Idle
            } catch (e: NoSpeechProviderException) {
                _state.value = DictationState.Failed(UiText.Resource(R.string.dictation_error_no_provider))
            } catch (e: IOException) {
                _state.value = DictationState.Failed(
                    UiText.Resource(R.string.dictation_error_transcription_failed_reason, listOf(e.message ?: e.javaClass.simpleName)),
                )
            } catch (e: ProviderException) {
                _state.value = DictationState.Failed(e.message?.let(UiText::Raw) ?: UiText.Resource(R.string.dictation_error_transcription_failed))
            } finally {
                audio.delete()
            }
        }
    }

    fun cancel() {
        job?.cancel()
        localSession?.cancel()
        localSession = null
        recognizer?.cancel()
        systemResult?.cancel()
        systemResult = null
        recorder.cancel()
        resetLiveLevels()
        _state.value = DictationState.Idle
    }

    fun fail(message: UiText) {
        resetLiveLevels()
        _state.value = DictationState.Failed(message)
    }

    fun dismissError() {
        if (_state.value is DictationState.Failed) _state.value = DictationState.Idle
    }

    private suspend fun trackRecording(startedAt: Long, level: () -> Float, liveText: () -> String?) {
        val limit = recordingLimitMs()
        val smoother = LevelSmoother()
        val contrast = LevelContrast()
        var levels = emptyList<Float>()
        while (true) {
            val elapsed = clock() - startedAt
            val loudness = smoother.accept(contrast.accept(AudioLevel.perceptual(level())))
            levels = (levels + loudness).takeLast(WAVEFORM_BARS)
            _elapsedMs.value = elapsed
            _levels.value = levels
            _state.value = DictationState.Recording(liveText())
            if (elapsed >= limit) return finish()
            delay(LEVEL_POLL_MS)
        }
    }

    private fun resetLiveLevels() {
        _levels.value = emptyList()
        _elapsedMs.value = 0L
    }

    private suspend fun recordingLimitMs(): Long {
        // ApiFormat.DEEPSEEK is gone upstream; DeepSeek transcription runs
        // over the OpenAI format now, so spot it by endpoint/name and keep
        // its shorter recording cap.
        val provider = settings.current().voice.transcriptionProvider
        val deepSeek = provider != null &&
            (provider.baseUrl.contains(DEEPSEEK_MARKER, ignoreCase = true) ||
                provider.name.contains(DEEPSEEK_MARKER, ignoreCase = true))
        return if (deepSeek) DEEPSEEK_MAX_RECORDING_MS else MAX_RECORDING_MS
    }

    private suspend fun transcribe(audio: File): String {
        val voice = settings.current().voice
        val provider = voice.transcriptionProvider ?: throw NoSpeechProviderException()
        return transcriber.transcribe(provider.asEndpointProfile(), provider.transcriptionModel, voice.language, audio, VoiceRecorder.MIME_TYPE)
    }

    override fun onCleared() {
        job?.cancel()
        localSession?.cancel()
        recognizer?.cancel()
        recorder.cancel()
    }

    companion object {
        const val WAVEFORM_BARS = 512
        private const val LEVEL_POLL_MS = 80L
        private const val MAX_RECORDING_MS = 5 * 60 * 1_000L
        private const val DEEPSEEK_MAX_RECORDING_MS = 2 * 60 * 1_000L
        private const val DEEPSEEK_MARKER = "deepseek"
        private const val RESULT_TIMEOUT_MS = 10_000L
    }
}

class NoSpeechProviderException : IllegalStateException("No speech recognition provider configured")
