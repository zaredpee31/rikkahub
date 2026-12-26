package me.rerere.rikkahub.ui.hooks

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.asr.ASRState
import me.rerere.asr.ASRStatus
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.sqrt

/** Capture first, transcribe on release. Only chat notes retain the original WAV. */
internal class LocalVoiceNote(
    private val context: Context, private val scope: CoroutineScope, private val textOnly: Boolean = false
) : CustomAsrState {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        .setAcceptsDelayedFocusGain(false)
        .build()

    private val status = MutableStateFlow(ASRState(isAvailable = true))
    override val state = status.asStateFlow()
    private var session: Job? = null
    private var send: ((String, String) -> Unit)? = null

    // Main thread owns the session; native calls run in a single sequential decoder.
    override fun begin(onError: ((String) -> Unit)?): Boolean {
        if (!scope.isActive || session?.isCompleted == false) return false
        if (audioManager.requestAudioFocus(audioFocusRequest) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            if (onError != null) onError("暂时无法录音")
            else status.value = ASRState(isAvailable = true, errorMessage = "暂时无法录音")
            return false
        }
        status.value = ASRState(status = ASRStatus.Listening, isAvailable = true)
        session = scope.launch {
            var pending: File? = null
            var error: String? = null
            try {
                val (audio, text) = record()
                ensureActive()
                if (send == null) return@launch
                if (audio.isEmpty() || text.isBlank()) {
                    error = "没听清，再说一次"
                    return@launch
                }
                if (textOnly) {
                    send?.invoke(text, "")
                    return@launch
                }
                val file = File(context.filesDir, "voice/${UUID.randomUUID()}.wav")
                pending = file
                withContext(Dispatchers.IO) {
                    file.parentFile?.mkdirs()
                    file.writeBytes(wav(audio))
                }
                val deliver = send ?: return@launch
                val secs = (audio.size / (RATE * 2)).coerceIn(1, 60)
                deliver("[语音:$secs]$text", file.absolutePath)
                pending = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: LinkageError) {
                error = "本地识别组件加载失败"
            } catch (_: Exception) {
                error = "录音或本地识别失败，请重试"
            } finally {
                runCatching { audioManager.abandonAudioFocusRequest(audioFocusRequest) }
                runCatching { pending?.delete() }
                send = null
                val failure = error?.takeIf { isActive }
                // Radio uses its own state to show inline errors; never replay a chat toast.
                status.value = ASRState(isAvailable = true, errorMessage = if (onError == null) failure else null)
                if (failure != null) onError?.invoke(failure)
            }
        }
        return true
    }

    override fun finish(deliver: (String, String) -> Unit) {
        if (status.value.status != ASRStatus.Listening) return
        send = deliver
        status.update { it.copy(status = ASRStatus.Stopping) }
    }

    override fun cancel() {
        send = null
        session?.cancel()
    }

    fun dispose() {
        cancel()
    }

    @SuppressLint("MissingPermission")
    private suspend fun record(): Pair<ByteArray, String> = coroutineScope {
        val pcm = ByteArrayOutputStream()
        val preload = async { LocalSenseVoice.warm(context) }
        withContext(Dispatchers.IO) {
            val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            require(min > 0)
            // Use Android's recognition input rather than call echo/noise processing for voice notes.
            val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(8192, min * 2))
            try {
                ensureActive()
                mic.startRecording()
                check(mic.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                val buf = ShortArray(640)
                val bytes = ByteBuffer.allocate(buf.size * 2).order(ByteOrder.LITTLE_ENDIAN)
                var remaining = RATE * 60
                while (isActive && status.value.status == ASRStatus.Listening) {
                    if (remaining == 0) {
                        mic.stop()
                        while (status.value.status == ASRStatus.Listening) kotlinx.coroutines.delay(40)
                        break
                    }
                    val count = mic.read(buf, 0, minOf(remaining, buf.size), AudioRecord.READ_BLOCKING)
                    ensureActive()
                    check(count > 0)
                    remaining -= count
                    bytes.clear()
                    var energy = 0.0
                    for (i in 0 until count) {
                        bytes.putShort(buf[i])
                        energy += buf[i].toDouble() * buf[i].toDouble()
                    }
                    pcm.write(bytes.array(), 0, count * 2)
                    val level = (sqrt(energy / count) / 6500.0).toFloat().coerceIn(0f, 1f)
                    val seconds = (RATE * 60 - remaining) / RATE
                    status.update { it.copy(amplitudes = it.amplitudes.takeLast(13) + level,
                        transcript = "%02d:%02d".format(seconds / 60, seconds % 60)) }
                }
            } finally {
                runCatching { mic.stop() }
                mic.release()
            }
        }
        ensureActive()
        val audio = pcm.toByteArray()
        if (audio.isEmpty()) return@coroutineScope audio to ""
        status.update { it.copy(transcript = "正在识别…") }
        preload.await()
        val samples = withContext(Dispatchers.Default) {
            val words = ByteBuffer.wrap(audio).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            FloatArray(words.remaining()) { words.get().toFloat() / 32768f }
        }
        audio to LocalSenseVoice.recognize(context, samples)
    }

    private fun wav(pcm: ByteArray): ByteArray = ByteBuffer.allocate(44 + pcm.size)
        .order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + pcm.size); put("WAVEfmt ".toByteArray())
            putInt(16); putShort(1); putShort(1); putInt(RATE); putInt(RATE * 2)
            putShort(2); putShort(16); put("data".toByteArray()); putInt(pcm.size); put(pcm)
        }.array()

    private companion object { const val RATE = 16000 }
}
