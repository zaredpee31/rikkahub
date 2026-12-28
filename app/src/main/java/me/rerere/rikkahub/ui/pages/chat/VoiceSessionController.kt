package me.rerere.rikkahub.ui.pages.chat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import me.rerere.asr.ASRController
import me.rerere.asr.ASRStatus
import me.rerere.rikkahub.R
import me.rerere.rikkahub.utils.stripMarkdown
import me.rerere.tts.provider.TTSProviderSetting
import me.rerere.rikkahub.service.MessageQueuePausedException

internal data class CallControls(
    val started: Long = 0L,
    val muted: Boolean = false,
    val speaker: Boolean = true,
) {
    fun duration(): String {
        val secs = if (started == 0L) 0L else (android.os.SystemClock.elapsedRealtime() - started) / 1000L
        return "%02d:%02d".format(java.util.Locale.ROOT, secs / 60, secs % 60)
    }
}

enum class VoicePhase { Off, Connecting, Listening, Transcribing, Waiting, Speaking, Error }

data class VoiceSessionState(
    val phase: VoicePhase = VoicePhase.Off,
    val transcript: String = "",
    val error: String? = null,
    val pendingReplies: Int = 0,
) {
    val isActive: Boolean get() = phase != VoicePhase.Off && phase != VoicePhase.Error
}

/** Capture and generation run independently. Only TTS owns an exclusive microphone pause. */
class VoiceSessionController(
    private val scope: CoroutineScope,
    private val getString: (Int) -> String,
    private val enqueueMessage: (String) -> Deferred<String?>,
) {
    private val mutableState = MutableStateFlow(VoiceSessionState())
    val state = mutableState.asStateFlow()
    private var job: Job? = null

    private sealed interface Event {
        data class Utterance(val text: String) : Event
        data class Reply(val text: String?) : Event
        data class Failed(val error: Exception) : Event
    }

    private var live: LocalCall? = null
    private val controls = MutableStateFlow(CallControls())
    internal val buttons = controls.asStateFlow()

    internal fun mute() {
        val call = live ?: return
        call.muted = !call.muted
        controls.update { it.copy(muted = call.muted) }
        if (call.muted && state.value.phase == VoicePhase.Transcribing) {
            mutableState.value = VoiceSessionState(VoicePhase.Listening)
        }
    }

    internal fun toggleSpeaker() {
        val next = !controls.value.speaker
        if (live?.route(next) == true) controls.update { it.copy(speaker = next) }
    }

    internal fun startLive(
        context: android.content.Context,
        voice: TTSProviderSetting.MiniMax,
        phone: me.rerere.rikkahub.service.ChatService.PhoneCall,
    ) {
        if (job?.isCompleted == false) return
        mutableState.value = VoiceSessionState(VoicePhase.Connecting)
        job = scope.launch {
            val events = Channel<Pair<String, String>>(Channel.UNLIMITED)
            val call = LocalCall(context)
            live = call
            controls.value = CallControls()
            var pending: Job? = null
            val capture = launch {
                try {
                    call.listen { type, text -> events.trySend(type to text) }
                } catch (e: LinkageError) {
                    events.trySend("error" to "本地识别组件加载失败")
                } catch (e: Exception) {
                    if (isActive) events.trySend("error" to "本地识别或麦克风启动失败")
                }
            }
            try {
                for ((type, text) in events) {
                    if (type == "ready") controls.update { it.copy(started = android.os.SystemClock.elapsedRealtime()) }
                    if (call.muted && (type == "speech" || type == "final")) continue
                    when (type) {
                        "error" -> {
                            mutableState.value = VoiceSessionState(VoicePhase.Error, error = text)
                            return@launch
                        }
                        "ready" -> {
                            mutableState.value = VoiceSessionState(VoicePhase.Listening)
                        }
                        "silence" -> if (state.value.phase == VoicePhase.Transcribing) {
                            mutableState.value = VoiceSessionState(VoicePhase.Listening)
                        }
                        "speech" -> if (pending?.isActive != true) {
                            mutableState.value = VoiceSessionState(VoicePhase.Transcribing)
                        }
                        "final" -> {
                            // Never revoke a response based on volume or VAD alone.
                            val previous = pending
                            previous?.cancel()
                            call.stopReply()
                            mutableState.value = VoiceSessionState(VoicePhase.Waiting)
                            pending = launch response@{
                                try {
                                    val answer = phone.answer(text)
                                    if (!isActive) return@response
                                    val speech = answer.stripMarkdown().trim()
                                    if (speech.isNotEmpty()) {
                                        call.speak(voice, speech) {
                                            if (isActive) mutableState.value = VoiceSessionState(VoicePhase.Speaking)
                                        }
                                        if (isActive) phone.heard(speech)
                                    }
                                    if (isActive) mutableState.value = VoiceSessionState(VoicePhase.Listening)
                                } catch (e: Exception) {
                                    if (isActive) events.trySend("error" to "回复中断，请检查当前会话和 MiniMax 语音设置")
                                }
                            }
                        }
                    }
                }
                mutableState.value = VoiceSessionState()
            } finally {
                capture.cancel()
                pending?.cancel()
                events.close()
                live = null
                phone.finish(controls.value.duration())
            }
        }
    }

    fun start(
        createAsr: () -> ASRController,
        speak: (suspend (String) -> Unit)?,
        stopSpeaking: () -> Unit,
        listenWhileReplying: Boolean = true,
    ) {
        if (job?.isCompleted == false) return
        mutableState.value = VoiceSessionState(VoicePhase.Connecting)
        job = scope.launch {
            try {
                stopSpeaking()
                delay(200)
                runSession(createAsr, speak, listenWhileReplying)
            } catch (e: Exception) {
                if (e is CancellationException && !currentCoroutineContext().isActive) throw e
                mutableState.update {
                    it.copy(
                        phase = VoicePhase.Error,
                        error = when (e) {
                            is TimeoutCancellationException -> "Speech recognition timed out. Restart voice mode."
                            is MessageQueuePausedException -> getString(R.string.chat_page_voice_queue_paused)
                            else -> e.message ?: getString(R.string.chat_page_voice_failed)
                        },
                    )
                }
            } finally {
                stopSpeaking()
            }
        }
    }

    private suspend fun runSession(
        createAsr: () -> ASRController,
        speak: (suspend (String) -> Unit)?,
        listenWhileReplying: Boolean,
    ) = coroutineScope {
        val events = Channel<Event>(Channel.UNLIMITED)
        val submitted = Channel<Deferred<String?>>(Channel.UNLIMITED)
        val replies = ArrayDeque<String>()
        var asr: ASRController? = null
        var capture: Job? = null

        // Await replies in submission order, without blocking capture. Queue removal returns null.
        launch {
            try {
                for (reply in submitted) events.send(Event.Reply(reply.await()))
            } catch (e: Exception) {
                if (e is CancellationException && !isActive) throw e
                events.send(Event.Failed(e))
            }
        }

        try {
            while (isActive) {
                // Finish any sentence already in progress before giving TTS the microphone pause.
                if (speak != null && replies.isNotEmpty() && asr?.state?.value?.voiceTurn?.itemId == null) {
                    capture?.cancelAndJoin()
                    capture = null
                    asr = null
                    mutableState.update { it.copy(phase = VoicePhase.Speaking) }
                    speak(replies.removeFirst())
                    delay(300) // Let the loudspeaker's tail decay before opening the microphone.
                    continue
                }
                // Turn-based mode keeps the microphone closed until every reply has arrived and been spoken.
                if (capture == null && !listenWhileReplying && state.value.pendingReplies > 0) {
                    mutableState.update { it.copy(phase = VoicePhase.Waiting) }
                } else if (capture == null) {
                    mutableState.update { it.copy(phase = VoicePhase.Connecting, transcript = "") }
                    val recorder = createAsr()
                    asr = recorder
                    capture = launch(start = CoroutineStart.UNDISPATCHED) {
                        try {
                            events.send(Event.Utterance(listen(recorder)))
                        } catch (e: Exception) {
                            if (e is CancellationException && !isActive) throw e
                            events.send(Event.Failed(e))
                        }
                    }
                }
                when (val event = events.receive()) {
                    is Event.Utterance -> {
                        capture?.join()
                        capture = null
                        asr = null
                        if (event.text.isNotBlank()) {
                            val reply = enqueueMessage(event.text)
                            mutableState.update {
                                it.copy(transcript = event.text, pendingReplies =
                                    it.pendingReplies + 1)
                            }
                            submitted.send(reply)
                        }
                    }
                    is Event.Reply -> {
                        mutableState.update { it.copy(pendingReplies = (it.pendingReplies - 1).coerceAtLeast(0)) }
                        event.text?.takeIf { speak != null && it.isNotBlank() }?.let { replies.addLast(it) }
                    }
                    is Event.Failed -> throw event.error
                }
            }
        } finally {
            capture?.cancel()
            // Submitted messages belong to the chat queue; leaving voice mode only detaches observers.
            submitted.close()
        }
    }

    private suspend fun listen(asr: ASRController): String {
        try {
            asr.start {}
            withTimeout(15_000) {
                asr.state.first {
                    check(it.errorMessage == null) { it.errorMessage.orEmpty() }
                    it.status != ASRStatus.Connecting
                }.also {
                    check(
                        it.status == ASRStatus.Listening || it.voiceTurn.isComplete
                    ) { "Unable to start speech recognition" }
                }
            }
            val ended = withTimeout(120_000) {
                asr.state.onEach {
                    check(it.errorMessage == null) { it.errorMessage.orEmpty() }
                    check(
                        it.status == ASRStatus.Listening || it.voiceTurn.isComplete
                    ) { "Speech recognition disconnected" }
                    mutableState.update { current ->
                        current.copy(
                            phase = VoicePhase.Listening,
                            transcript = it.transcript
                        )
                    }
                }.first { it.voiceTurn.speechEnded }
            }
            asr.pauseCapture()
            mutableState.update { it.copy(phase = VoicePhase.Transcribing, transcript = ended.transcript) }
            return withTimeout(15_000) {
                asr.state.first {
                    check(it.errorMessage == null) { it.errorMessage.orEmpty() }
                    check(it.voiceTurn.isComplete || it.status == ASRStatus.Listening) {
                        "Speech recognition disconnected before the final transcript was received"
                    }
                    it.voiceTurn.isComplete
                }.voiceTurn.finalText.orEmpty()
            }
        } finally {
            asr.dispose()
        }
    }

    fun stop() {
        job?.cancel()
        mutableState.value = VoiceSessionState()
    }
}
