package me.rerere.rikkahub.companion

import org.junit.Assert.*
import org.junit.Test

class RadioCaptionsTest {
    @Test fun punctuation() {
        assertEquals(listOf("第一句。", "真的？！", "“是呀。”", "还有3.5秒……", "最后"),
            RadioSentences.split("第一句。真的？！“是呀。”还有3.5秒……\n最后"))
        assertEquals(emptyList<String>(), RadioSentences.split("  "))
    }
    @Test fun mediaClock() {
        val cues = listOf("你好。", "在吗？")
        assertEquals(1, RadioSentences.visible(cues, 0.01))
        assertEquals(1, RadioSentences.visible(cues, 0.49))
        assertEquals(2, RadioSentences.visible(cues, 0.50))
        assertEquals(2, RadioSentences.visible(cues, 1.0))
        assertEquals(0, RadioSentences.visible(emptyList(), .5))
    }
}
