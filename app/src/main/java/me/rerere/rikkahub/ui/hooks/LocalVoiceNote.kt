package me.rerere.rikkahub.ui.hooks

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineZipformer2CtcModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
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

/** One press = one PCM buffer and one stream. Only release commits a message. */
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
    private var model: OnlineRecognizer? = null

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
        val job = session
        if (job == null) return
        job.invokeOnCompletion { model?.release(); model = null }
    }

    @SuppressLint("MissingPermission")
    private suspend fun record(): Pair<ByteArray, String> = coroutineScope {
        val pcm = ByteArrayOutputStream()
        // Stop microphone reads independently of model loading. Queue bounded by 60s of PCM.
        val chunks = Channel<ShortArray>(capacity = 1500)
        val capture = launch(Dispatchers.IO) {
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
                    status.update { it.copy(amplitudes = it.amplitudes.takeLast(13) + level) }
                    chunks.send(buf.copyOf(count))
                }
            } finally {
                runCatching { mic.stop() }
                mic.release()
                chunks.close()
            }
        }
        val text = withContext(Dispatchers.Default) {
            val engine = model ?: OnlineRecognizer(
                assetManager = context.assets,
                config = OnlineRecognizerConfig(
                    modelConfig = OnlineModelConfig(
                        zipformer2Ctc = OnlineZipformer2CtcModelConfig(model = "call-zh/model.int8.onnx"),
                        tokens = "call-zh/tokens.txt",
                    ),
                    enableEndpoint = false,
                ),
            ).also { model = it }
            ensureActive()
            val stream = engine.createStream()
            try {
                val decoder = currentCoroutineContext()
                fun decode() {
                    while (engine.isReady(stream)) {
                        decoder.ensureActive()
                        engine.decode(stream)
                    }
                }
                for (chunk in chunks) {
                    ensureActive()
                    stream.acceptWaveform(FloatArray(chunk.size) { chunk[it] / 32768f }, RATE)
                    decode()
                    val partial = engine.getResult(stream).text.replace("<unk>", "…").trim()
                    status.update { it.copy(transcript = partial) }
                }
                ensureActive()
                // Synthetic silence flushes the last chunk; never recorded or played.
                stream.acceptWaveform(FloatArray(RATE / 2), RATE)
                stream.inputFinished()
                decode()
                val finalText = engine.getResult(stream).text.trim()
                if (finalText.replace("<unk>", "").isBlank()) "" else finalText.replace("<unk>", "…")
            } finally {
                stream.release()
            }
        }
        capture.join()
        pcm.toByteArray() to text
    }

    private fun wav(pcm: ByteArray): ByteArray = ByteBuffer.allocate(44 + pcm.size)
        .order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + pcm.size); put("WAVEfmt ".toByteArray())
            putInt(16); putShort(1); putShort(1); putInt(RATE); putInt(RATE * 2)
            putShort(2); putShort(16); put("data".toByteArray()); putInt(pcm.size); put(pcm)
        }.array()

    private companion object { const val RATE = 16000 }
}
