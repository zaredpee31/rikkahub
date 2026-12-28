package me.rerere.rikkahub.ui.pages.chat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallSpeechTest {
    @Test fun candidateNeedsSustainedActivityAndClearsOnMute() {
        val gate = CallSpeech.Activity()
        assertFalse(gate.push(true))
        repeat(8) { assertFalse(gate.push(false)) }
        repeat(3) { assertFalse(gate.push(true)) }
        assertTrue(gate.push(true))
        gate.clear()
        assertFalse(gate.push(true))
    }
    @Test fun impulsesAndPunctuationCannotTakeTheFloor() {
        val samples = FloatArray(32000)
        assertFalse(CallSpeech.hasVoice(samples))
        for (i in samples.indices step 3200) samples.fill(.8f, i, i + 480)
        assertFalse(CallSpeech.hasVoice(samples))
        assertFalse(CallSpeech.hasWords("……。！？"))
    }
    @Test fun briefInterjectionSurvivesAnAdjacentClick() {
        val samples = FloatArray(16000)
        samples[0] = .95f
        for (i in 640..3519) samples[i] = if (i % 64 < 32) .015f else -.015f
        assertTrue(CallSpeech.hasVoice(samples))
        assertTrue(CallSpeech.hasWords("嗯"))
        assertTrue(CallSpeech.hasWords("等等！"))
    }
}
