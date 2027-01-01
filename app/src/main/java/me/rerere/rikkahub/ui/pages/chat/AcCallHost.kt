// SPDX-License-Identifier: AGPL-3.0
// Orbis@2700785 VoiceMode + OrbisVoiceCallRuntime. AC owns foreground UI, local ASR and ephemeral history.
package me.rerere.rikkahub.ui.pages.chat

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import me.rerere.asr.providers.BatchVoiceASRController
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.orbis.voice.VoiceStreamingReplyChannel
import me.rerere.rikkahub.service.AndroidVoiceCallAudioRouting
import me.rerere.rikkahub.service.ChatService
import me.rerere.rikkahub.service.VoiceCallAudioDeviceKind
import me.rerere.rikkahub.service.VoiceCallAudioDeviceRole
import me.rerere.rikkahub.service.VoiceCallAudioRouteSnapshot
import me.rerere.rikkahub.service.VoiceCallCleanup
import me.rerere.rikkahub.service.voiceCallCleanupError
import me.rerere.rikkahub.ui.hooks.LocalSenseVoice
import me.rerere.tts.controller.orbis.TtsController
import me.rerere.tts.provider.TTSManager
import me.rerere.tts.provider.TTSProviderSetting

internal class AcCallHost(
    private val context: Context, private val scope: CoroutineScope, private val voice: VoiceSessionController,
) {
    val started = MutableStateFlow(0L)
    val diagnostic = MutableStateFlow<String?>(null)
    val route = MutableStateFlow(VoiceCallAudioRouteSnapshot())
    private var active: Job? = null
    private var routing: AndroidVoiceCallAudioRouting? = null

    fun duration(): String {
        val seconds = if (started.value == 0L) 0L else (SystemClock.elapsedRealtime() - started.value) / 1000L
        return "%02d:%02d".format(java.util.Locale.ROOT, seconds / 60, seconds % 60)
    }

    fun stop() {
        active?.cancel()
        voice.stop()
    }

    fun toggleSpeaker() {
        val backend = routing ?: return
        val current = route.value
        val speaker = current.legacySpeakerOn ?: (current.activeOutput?.kind == VoiceCallAudioDeviceKind.SPEAKER)
        scope.launch {
            if (backend !== routing) return@launch
            if (!current.modernRouting) backend.selectLegacySpeaker(!speaker)
            else if (!speaker) current.availableOutputs.firstOrNull { it.role == VoiceCallAudioDeviceRole.SPEAKER }?.let { backend.selectDevice(it.id) }
            else {
                val target = current.availableOutputs.firstOrNull { it.kind == VoiceCallAudioDeviceKind.EXTERNAL }
                    ?: current.availableOutputs.firstOrNull { it.role == VoiceCallAudioDeviceRole.EARPIECE }
                if (target != null) backend.selectDevice(target.id) else backend.restoreAuto()
            }
        }
    }

    fun start(phone: ChatService.PhoneCall, manager: TTSManager, selected: TTSProviderSetting.MiniMax, settings: Settings) {
        if (active?.isCompleted == false || !voice.isStopped) return
        diagnostic.value = null
        started.value = 0L
        route.value = VoiceCallAudioRouteSnapshot()
        active = scope.launch {
            val lifetime = coroutineContext.job
            val ended = CompletableDeferred<String?>()
            val cleanup = VoiceCallCleanup()
            val audio = checkNotNull(context.getSystemService(AudioManager::class.java))
            var focused = false
            var accepted = false
            var player: TtsController? = null
            var failure: String? = null
            val requests = SupervisorJob(lifetime)
            val turns = CoroutineScope(coroutineContext + requests)
            val streams = mutableMapOf<Deferred<String?>, VoiceStreamingReplyChannel>()
            val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setOnAudioFocusChangeListener { change ->
                    if (lifetime.isActive) {
                        focused = change == AudioManager.AUDIOFOCUS_GAIN
                        if (change == AudioManager.AUDIOFOCUS_LOSS) ended.complete("通话音频焦点已被其他应用接管")
                        if (accepted) voice.setAudioFocusSuspended(!focused || !route.value.confirmed)
                    }
                }.build()
            val backend = AndroidVoiceCallAudioRouting(audio, this, mayUpdate = { lifetime.isActive && focused },
                microphoneMuted = { !voice.state.value.microphoneEnabled },
                onWaiting = { if (accepted) voice.setAudioFocusSuspended(true) },
                onReady = { if (accepted && focused) voice.setAudioFocusSuspended(false) },
                onUnavailable = { ended.complete("未能确认通话音频输出，请检查耳机或系统音频") },
                onRouteChanged = { route.value = it })
            routing = backend
            try {
                focused = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                check(focused && backend.start())
                LocalSenseVoice.warm(context)
                ensureActive()
                check(focused && !ended.isCompleted && voice.isStopped)
                val callPlayer = TtsController(context, manager, audioUsage = AudioAttributes.USAGE_VOICE_COMMUNICATION)
                player = callPlayer
                callPlayer.setProvider(selected)
                callPlayer.setSpeed(settings.defaultTTSPlaybackSpeed)
                accepted = true
                voice.start(
                    createAsr = {
                        BatchVoiceASRController(context, transcribe = { pcm ->
                            val samples = FloatArray(pcm.size / 2) { i ->
                                ((pcm[i * 2].toInt() and 255) or (pcm[i * 2 + 1].toInt() shl 8)) / 32768f
                            }
                            try { LocalSenseVoice.recognize(context, samples) } finally { samples.fill(0f) }
                        })
                    },
                    enqueueRecognizedMessage = { transcript ->
                        val stream = VoiceStreamingReplyChannel()
                        val result = turns.async(start = CoroutineStart.LAZY) {
                            try { phone.answer(transcript.corrected, stream) }
                            catch (e: Throwable) { stream.abort(); throw e }
                        }
                        streams[result] = stream
                        result
                    },
                    streamForReply = { streams.remove(it) },
                    cancelPendingReply = { it.cancel() },
                    freshHumanReplies = true,
                    speak = { reply ->
                        val spoken = prepareVoiceCallSpokenText(reply, settings.displaySetting.ttsOnlyReadQuoted,
                            settings.displaySetting.ttsOnlyReadOutsideBrackets)
                        if (spoken.isNotBlank()) callPlayer.speakAndAwait(spoken)
                    },
                    speakStream = { chunks -> callPlayer.speakStreamAndAwait(chunks) },
                    stopSpeaking = callPlayer::stop,
                    setOutputMuted = callPlayer::setOutputMuted,
                    isHeadsetConnected = { confirmedHeadsetRoute(audio) },
                    allowHardwareAecDuplex = { android.media.audiofx.AcousticEchoCanceler.isAvailable() },
                    onConnected = { started.value = SystemClock.elapsedRealtime() },
                    onEnded = { ended.complete(it) },
                )
                failure = ended.await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: LinkageError) {
                failure = "本地语音组件未能加载"
            } catch (_: Exception) {
                failure = "通话启动失败，请检查麦克风、识别组件和音频输出"
            } finally {
                accepted = false
                routing = null
                requests.cancel()
                withContext(NonCancellable) {
                    cleanup.attemptSuspending("VOICE_SESSION_JOIN") { cleanup.include(voice.stopAndJoin()) }
                    cleanup.attempt("VOICE_OUTPUT") { player?.dispose() }
                    cleanup.attempt("VOICE_ROUTE") { cleanup.include(backend.close()) }
                    cleanup.attempt("VOICE_FOCUS") { audio.abandonAudioFocusRequest(focus) }
                    cleanup.attemptSuspending("VOICE_REQUESTS") { requests.join() }
                    cleanup.attempt("CALL_END") { phone.finish(duration()) }
                    diagnostic.value = voiceCallCleanupError(failure, cleanup.failures)
                }
            }
        }
    }
    @Suppress("DEPRECATION")
    private fun confirmedHeadsetRoute(audio: AudioManager): Boolean = if (Build.VERSION.SDK_INT >= 31) {
        audio.communicationDevice?.type in setOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_HEARING_AID)
    } else audio.isWiredHeadsetOn || audio.isBluetoothScoOn
}
