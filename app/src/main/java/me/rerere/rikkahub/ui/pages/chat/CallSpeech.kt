package me.rerere.rikkahub.ui.pages.chat

/** Second check on a Silero segment, never a substitute for the speech detector.
 * 16 kHz mono. Compare 20 ms frame power to the strongest frame and reject
 * isolated transients even when the decoder would hallucinate a word. */
internal object CallSpeech {
    private const val FRAME = 320
    private const val FLOOR = .000004f

    private fun power(audio: FloatArray, start: Int, size: Int): Float {
        var sum = 0f
        for (i in start until start + size) sum += audio[i] * audio[i]
        return sum / size
    }

    fun active(audio: FloatArray, start: Int, size: Int) = power(audio, start, size) >= FLOOR

    // A short rolling history prevents a lone click from lighting up the call card.
    class Activity {
        private var mask = 0
        fun clear() { mask = 0 }
        fun push(loud: Boolean): Boolean {
            mask = ((mask shl 1) and 255) or (if (loud) 1 else 0)
            return Integer.bitCount(mask) >= 4
        }
    }

    fun hasVoice(audio: FloatArray): Boolean {
        val frames = FloatArray(audio.size / FRAME) { power(audio, it * FRAME, FRAME) }
        if (frames.size < 6) return false
        // Cap the relative floor: one loud click must not mask quieter speech beside it.
        val level = ((frames.maxOrNull() ?: 0f) * .01f).coerceIn(FLOOR, .000064f)
        var count = 0
        for (i in frames.indices) {
            if (frames[i] >= level) count++
            if (i >= 10 && frames[i - 10] >= level) count--
            if (count >= 6) return true
        }
        return false
    }

    fun hasWords(text: String) = text.any { it.isLetterOrDigit() }
}
