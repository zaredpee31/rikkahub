package me.rerere.rikkahub.ui.hooks

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One process-wide native model; a fresh offline stream per utterance. */
internal object LocalSenseVoice {
    const val RATE = 16000
    private val lock = Mutex()
    private var recognizer: OfflineRecognizer? = null

    private fun engine(context: Context): OfflineRecognizer = recognizer ?: OfflineRecognizer(
        assetManager = context.applicationContext.assets,
        config = OfflineRecognizerConfig(modelConfig = OfflineModelConfig(
            senseVoice = OfflineSenseVoiceModelConfig(
                model = "call-zh/model.int8.onnx", language = "zh", useInverseTextNormalization = false
            ),
            tokens = "call-zh/tokens.txt", numThreads = 2
        ))
    ).also { recognizer = it }

    suspend fun warm(context: Context) = withContext(Dispatchers.Default) {
        lock.withLock { ensureActive(); engine(context); Unit }
    }

    // Only detects speech boundaries, never transcribes. Keep the call's 1.4 s pause.
    fun detector(context: Context): Vad = Vad(
        assetManager = context.applicationContext.assets,
        config = VadModelConfig(sileroVadModelConfig = SileroVadModelConfig(
            model = "call-zh/silero_vad.onnx", minSilenceDuration = 1.4f,
            threshold = .65f, minSpeechDuration = .224f, maxSpeechDuration = 24f, windowSize = 512
        ), sampleRate = RATE)
    )

    suspend fun recognize(context: Context, samples: FloatArray): String = withContext(Dispatchers.Default) {
        if (samples.isEmpty()) return@withContext ""
        lock.withLock {
            ensureActive()
            val asr = engine(context)
            val parts = mutableListOf<String>()
            var pos = 0
            while (pos < samples.size) {
                currentCoroutineContext().ensureActive()
                val end = endOfPart(samples, pos)
                val audio = if (pos == 0 && end == samples.size) samples else samples.copyOfRange(pos, end)
                val stream = asr.createStream()
                try {
                    stream.acceptWaveform(audio, RATE)
                    asr.decode(stream)
                    currentCoroutineContext().ensureActive()
                    val text = asr.getResult(stream).text.replace(Regex("<[|][^>]*[|]>"), "").trim()
                    if (text.replace("<unk>", "").isNotBlank()) parts += text.replace("<unk>", "…")
                } finally { stream.release() }
                pos = end
            }
            parts.joinToString("")
        }
    }

    // Keep long notes within SenseVoice's short-utterance range. Split only after release,
    // at a quiet window. No overlap, dropped tail, or second recognition pass.
    internal fun endOfPart(samples: FloatArray, start: Int): Int {
        if (samples.size - start <= 28 * RATE) return samples.size
        var best = start + 24 * RATE
        var least = Float.POSITIVE_INFINITY
        val half = RATE / 40
        for (at in start + 20 * RATE..start + 26 * RATE step half) {
            var power = 0f
            for (i in at - half until at + half) power += samples[i] * samples[i]
            if (power < least) { best = at; least = power }
        }
        return best
    }
}
