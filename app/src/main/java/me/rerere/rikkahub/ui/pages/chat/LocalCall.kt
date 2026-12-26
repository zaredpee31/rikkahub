// SPDX-License-Identifier: AGPL-3.0
// Audio settings and two-frame barge-in adapted 2026-12-25 from FuyueVoicePlugin.java:
// https://github.com/TangfanOVO/fuyue/tree/1ceafdb0fea21b927a37127eaf4b6cd04eb0eb06
// Local sherpa-onnx input and the selected MiniMax voice.
package me.rerere.rikkahub.ui.pages.chat

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineZipformer2CtcModelConfig
import kotlinx.coroutines.Dispatchers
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
import kotlin.math.abs
import kotlin.math.max

internal class LocalCall(private val context: Context) {
    @Volatile var muted = false
    @Volatile private var routing: AudioManager? = null

    @Suppress("DEPRECATION")
    fun route(speaker: Boolean): Boolean {
        val manager = routing ?: return false
        return runCatching { manager.isSpeakerphoneOn = speaker }.isSuccess
    }

    private var track: AudioTrack? = null
    private var speechFrames = 0

    // Stop immediately on the capture thread, before ASR or network round trips.
    @Synchronized
    private fun interrupt(samples: ShortArray, count: Int): Boolean {
        val out = track ?: return false
        var energy = 0L
        var peak = 0
        for (i in 0 until count) {
            val v = samples[i].toInt()
            peak = max(peak, abs(v))
            energy += v.toLong() * v
        }
        speechFrames = if (peak >= 2500 && energy >= count * 700L * 700L) speechFrames + 1 else 0
        if (speechFrames < 2) return false
        track = null
        out.pause()
        out.flush()
        return true
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    suspend fun listen(event: (String, String) -> Unit) = withContext(Dispatchers.IO) {
        val manager = checkNotNull(context.getSystemService(AudioManager::class.java))
        val asr = OnlineRecognizer(
            assetManager = context.assets,
            config = OnlineRecognizerConfig(
                modelConfig = OnlineModelConfig(
                    zipformer2Ctc = OnlineZipformer2CtcModelConfig(model = "call-zh/model.int8.onnx"),
                    tokens = "call-zh/tokens.txt",
                ),
                enableEndpoint = true,
            ),
        )
        val previousMode = manager.mode
        val previousSpeaker = manager.isSpeakerphoneOn
        var mic: AudioRecord? = null
        var echo: AcousticEchoCanceler? = null
        var noise: NoiseSuppressor? = null
        try {
            ensureActive()
            manager.mode = AudioManager.MODE_IN_COMMUNICATION
            manager.isSpeakerphoneOn = true
            routing = manager
            val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            check(min > 0)
            val recorder = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(min * 2, 4096))
            mic = recorder
            check(recorder.state == AudioRecord.STATE_INITIALIZED)
            if (AcousticEchoCanceler.isAvailable()) {
                echo = AcousticEchoCanceler.create(recorder.audioSessionId)
                echo?.setEnabled(true)
            }
            if (NoiseSuppressor.isAvailable()) {
                noise = NoiseSuppressor.create(recorder.audioSessionId)
                noise?.setEnabled(true)
            }
            val stream = asr.createStream()
            try {
                recorder.startRecording()
                check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                event("ready", "")
                val pcm = ShortArray(640) // 40 ms, same as Fuyue's 1280-byte PCM16 buffer
                val floats = FloatArray(pcm.size)
                var last = ""
                var paused = false
                while (isActive) {
                    val count = recorder.read(pcm, 0, pcm.size, AudioRecord.READ_BLOCKING)
                    ensureActive()
                    check(count > 0)
                    if (muted) {
                        if (!paused) {
                            asr.reset(stream)
                            last = ""
                            speechFrames = 0
                        }
                        paused = true
                        continue
                    }
                    if (paused) {
                        paused = false
                        continue // discard the block already being recorded on unmute
                    }
                    if (interrupt(pcm, count)) event("interrupt", "")
                    for (i in 0 until count) floats[i] = pcm[i] / 32768f
                    stream.acceptWaveform(if (count == floats.size) floats else floats.copyOf(count), 16000)
                    while (asr.isReady(stream)) asr.decode(stream)
                    val text = asr.getResult(stream).text.trim()
                    if (text.isNotBlank() && text != last) event("partial", text)
                    last = text
                    if (asr.isEndpoint(stream)) {
                        asr.reset(stream)
                        last = ""
                        if (text.isNotBlank()) event("final", text)
                    }
                }
            } finally {
                stream.release()
            }
        } finally {
            runCatching { mic?.stop() }
            echo?.release()
            noise?.release()
            mic?.release()
            asr.release()
            routing = null
            manager.isSpeakerphoneOn = previousSpeaker
            manager.mode = previousMode
        }
    }

    // MiniMax t2a_v2, like AC's provider, but stream PCM directly into the voice call track.
    suspend fun speak(voice: TTSProviderSetting.MiniMax, text: String, onPlaying: () -> Unit) = withContext(Dispatchers.IO) {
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
                            ensureActive()
                            synchronized(this@LocalCall) {
                                check(track == null)
                                out.play()
                                speechFrames = 0
                                track = out
                            }
                            onPlaying()
                        }
                        var offset = 0
                        while (offset < bytes.size) {
                            ensureActive()
                            val n = synchronized(this@LocalCall) {
                                if (track !== out) throw kotlinx.coroutines.CancellationException("Interrupted")
                                out.write(bytes, offset, minOf(2400, bytes.size - offset), AudioTrack.WRITE_NON_BLOCKING)
                            }
                            check(n >= 0)
                            if (n == 0) delay(8) else { offset += n; written += n }
                        }
                    }
                    else -> Unit
                }
            }
            check(written > 0)
            // At most half a second of queued PCM normally remains. Never wait forever on route loss.
            withTimeout(3000L) {
                while (out.playbackHeadPosition.toLong() < written / 2 && synchronized(this@LocalCall) { track === out }) delay(12)
            }
        } finally {
            synchronized(this@LocalCall) { if (track === out) track = null }
            runCatching { out.pause(); out.flush() }
            out.release()
        }
    }

    private companion object {
        val http = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build()
    }
}
