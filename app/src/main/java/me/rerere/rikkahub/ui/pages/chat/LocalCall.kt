// SPDX-License-Identifier: AGPL-3.0
// Audio settings adapted 2026-12-25 from FuyueVoicePlugin.java:
// https://github.com/TangfanOVO/fuyue/tree/1ceafdb0fea21b927a37127eaf4b6cd04eb0eb06
// Local sherpa-onnx input and the selected MiniMax voice.
package me.rerere.rikkahub.ui.pages.chat

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import me.rerere.rikkahub.ui.hooks.LocalSenseVoice
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext
import me.rerere.common.http.SseEvent
import me.rerere.common.http.sseFlow
import me.rerere.tts.provider.TTSProviderSetting
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.max

internal class LocalCall(private val context: Context) {
    @Volatile private var muteEpoch = 0L
    @Volatile var muted = false
        set(value) {
            if (field != value) { field = value; muteEpoch++ }
        }
    @Volatile private var routing: CallRoute? = null
    @Volatile private var track: AudioTrack? = null
    @Volatile private var tailUntil = 0L
    fun route(speaker: Boolean) = routing?.select(speaker) == true
    fun isSpeaker() = routing?.speaker() == true

    @Volatile private var lowered = false
    // A tentative interjection can duck playback, never flush it or cancel a reply.
    @Synchronized
    private fun duck(value: Boolean) {
        if (value == lowered) return
        lowered = value
        track?.setVolume(if (value) .08f else 1f)
    }

    @Synchronized
    fun stopReply() {
        val out = track ?: return
        tailUntil = SystemClock.elapsedRealtime() + 180
        track = null
        runCatching { out.pause(); out.flush() }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    suspend fun listen(event: (String, String) -> Unit) = withContext(Dispatchers.IO) {
        val manager = checkNotNull(context.getSystemService(AudioManager::class.java))
        val previousMode = manager.mode
        val route = CallRoute(manager)
        var mic: AudioRecord? = null
        var echo: AcousticEchoCanceler? = null
        var noise: NoiseSuppressor? = null
        try {
            ensureActive()
            manager.mode = AudioManager.MODE_IN_COMMUNICATION
            routing = route
            if (!route.headset() && !route.speaker()) route.select(true)
            val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            check(min > 0)
            val recorder = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(min * 2, 4096))
            mic = recorder
            check(recorder.state == AudioRecord.STATE_INITIALIZED)
            if (AcousticEchoCanceler.isAvailable()) {
                echo = runCatching { AcousticEchoCanceler.create(recorder.audioSessionId) }.getOrNull()
                runCatching { echo?.setEnabled(true) }
            }
            if (NoiseSuppressor.isAvailable()) {
                noise = runCatching { NoiseSuppressor.create(recorder.audioSessionId) }.getOrNull()
                runCatching { noise?.setEnabled(true) }
            }
            LocalSenseVoice.warm(context)
            ensureActive()
            val vad = LocalSenseVoice.detector(context)
            try {
                recorder.startRecording()
                check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                val effect = echo
                event("ready", "")
                val pcm = ShortArray(640) // 40 ms, same as Fuyue's 1280-byte PCM16 buffer
                coroutineScope {
                    val turns = Channel<Pair<Long, FloatArray>>(capacity = 4)
                    // Keep capture and barge-in live while the previous utterance is decoded.
                    val decoder = launch(Dispatchers.Default) {
                        for ((epoch, samples) in turns) {
                            val stamp = SystemClock.elapsedRealtime()
                            if (muted || epoch != muteEpoch) continue
                            val text = if (CallSpeech.hasVoice(samples)) {
                                try { LocalSenseVoice.recognize(context, samples) }
                                catch (_: Exception) { ensureActive(); event("recognition", ""); continue }
                            } else ""
                            ensureActive()
                            if (!muted && epoch == muteEpoch) {
                                if (CallSpeech.hasWords(text)) {
                                    event("asr", (SystemClock.elapsedRealtime() - stamp).toString())
                                    event("final", text)
                                } else event("silence", "")
                            }
                        }
                    }
                    val window = FloatArray(512)
                    var used = 0
                    var epoch = muteEpoch
                    var detected = false
                    var ducked = false
                    var blocked = false
                    var safe = false
                    var modeReported = false
                    var nextCheck = 0L
                    var speaker = route.speaker()
                    val activity = CallSpeech.Activity()
                    try {
                        while (isActive) {
                            val count = recorder.read(pcm, 0, pcm.size, AudioRecord.READ_BLOCKING)
                            ensureActive()
                            check(count > 0)
                            val now = SystemClock.elapsedRealtime()
                            if (now >= nextCheck) {
                                nextCheck = now + 240
                                val headset = route.headset()
                                val actual = route.speaker()
                                if (speaker != actual) { speaker = actual; event("route", "") }
                                val canTalk = liveDuplex(headset, runCatching { effect?.enabled == true }.getOrDefault(false))
                                if (safe != canTalk || !modeReported) {
                                    modeReported = true
                                    event("mode", if (canTalk) "yes" else "no")
                                }
                                safe = canTalk
                            }
                            // Unsafe duplex: drain, never transcribe the speaker or its tail.
                            val block = !safe && (track != null || now < tailUntil)
                            if (epoch != muteEpoch || block != blocked) {
                                blocked = block
                                epoch = muteEpoch
                                vad.reset(); used = 0; detected = false
                                duck(false); ducked = false; activity.clear()
                                continue
                            }
                            if (muted || blocked) continue
                            for (i in 0 until count) {
                                window[used++] = pcm[i] / 32768f
                                if (used < window.size) continue
                                used = 0
                                vad.acceptWaveform(window)
                                val speaking = vad.isSpeechDetected()
                                val activeVoice = activity.push(CallSpeech.active(window, 0, window.size))
                                val reduce = speaking && (activeVoice || detected)
                                if (reduce && !detected) {
                                    detected = true
                                    event("speech", "")
                                }
                                if (!speaking && detected) {
                                    detected = false
                                    event("silence", "")
                                }
                                if (reduce != ducked) { duck(reduce); ducked = reduce }
                                while (!vad.empty()) {
                                    val audio = vad.front().samples
                                    vad.pop()
                                    if (audio.isNotEmpty() && !muted && epoch == muteEpoch) turns.send(epoch to audio)
                                }
                            }
                        }
                    } finally {
                        turns.cancel(); decoder.cancel()
                    }
                }
            } finally {
                vad.release()
            }
        } finally {
            runCatching { mic?.stop() }
            runCatching { echo?.release() }
            runCatching { noise?.release() }
            runCatching { mic?.release() }
            routing = null
            runCatching { route.close() }
            manager.mode = previousMode
        }
    }

    // MiniMax t2a_v2, like AC's provider, but stream PCM directly into the voice call track.
    suspend fun speak(voice: TTSProviderSetting.MiniMax, text: String, onAudio: () -> Unit, onPlaying: () -> Unit) = withContext(Dispatchers.IO) {
        val json = JSONObject().put("model", voice.model).put("text", text).put("stream", true)
            .put("stream_options", JSONObject().put("exclude_aggregated_audio", true))
            .put("voice_setting", JSONObject().put("voice_id", voice.voiceId).put("speed", voice.speed.toDouble()))
            .put("audio_setting", JSONObject().put("format", "pcm").put("sample_rate", 24000).put("channel", 1))
        val request = Request.Builder().url(voice.baseUrl.trimEnd('/') + "/t2a_v2")
            .header("Authorization", "Bearer ${voice.apiKey}")
            .post(json.toString().toRequestBody("application/json".toMediaType())).build()
        check(request.url.isHttps)
        val out = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(max(24000, AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)))
            .setTransferMode(AudioTrack.MODE_STREAM).build()
        try {
            var written = 0L
            var started = false
            fun observe(): Long {
                val head = out.playbackHeadPosition.toLong()
                if (!started && head > 0) { started = true; onPlaying() }
                return head
            }
            http.sseFlow(request).buffer(Channel.UNLIMITED).collect { item ->
                ensureActive()
                when (item) {
                    is SseEvent.Failure -> error("TTS")
                    is SseEvent.Event -> if (item.data != "[DONE]") {
                        val packet = JSONObject(item.data)
                        check((packet.optJSONObject("base_resp")?.optInt("status_code", 0) ?: 0) == 0)
                        val hex = packet.optJSONObject("data")?.optString("audio").orEmpty()
                        if (hex.isEmpty()) return@collect
                        check(hex.length % 4 == 0)
                        val bytes = ByteArray(hex.length / 2) { i ->
                            ((hex[2 * i].digitToInt(16) shl 4) or hex[2 * i + 1].digitToInt(16)).toByte()
                        }
                        if (written == 0L) {
                            onAudio()
                            ensureActive()
                            synchronized(this@LocalCall) {
                                check(track == null)
                                ensureActive()
                                if (lowered) out.setVolume(.08f)
                                out.play()
                                track = out
                            }
                        }
                        var offset = 0
                        var moved = SystemClock.elapsedRealtime()
                        while (offset < bytes.size) {
                            ensureActive()
                            val n = synchronized(this@LocalCall) {
                                if (track !== out) throw kotlinx.coroutines.CancellationException("Interrupted")
                                out.write(bytes, offset, minOf(2400, bytes.size - offset), AudioTrack.WRITE_NON_BLOCKING)
                            }
                            check(n >= 0)
                            observe()
                            if (n == 0) {
                                check(SystemClock.elapsedRealtime() - moved < 3000) { "playback" }
                                delay(8)
                            } else { moved = SystemClock.elapsedRealtime(); offset += n; written += n }
                        }
                    }
                    else -> Unit
                }
            }
            check(written > 0)
            // At most half a second of queued PCM normally remains. Never wait forever on route loss.
            withTimeout(3000L) {
                while (observe() < written / 2 && synchronized(this@LocalCall) { track === out }) delay(12)
            }
        } finally {
            synchronized(this@LocalCall) {
                if (track === out) { tailUntil = SystemClock.elapsedRealtime() + 180; track = null }
            }
            runCatching { out.pause(); out.flush() }
            out.release()
        }
    }

    private companion object {
        val http = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build()
    }
}
