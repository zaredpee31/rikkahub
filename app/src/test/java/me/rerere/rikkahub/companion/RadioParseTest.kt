package me.rerere.rikkahub.companion

import me.rerere.ai.ui.UIMessagePart
import org.junit.Assert.*
import org.junit.Test

class RadioParseTest {
    private val plan = "submit_plan"
    private val args = """{"subject":"茶"}"""
    private fun call(name: String = plan, input: String = args) =
        UIMessagePart.Tool(toolCallId = "1", toolName = name, input = input)

    @Test fun captureArgumentsNotText() {
        val text = UIMessagePart.Text(text = """{"subject":"不采用"}""")
        assertEquals(args, formInput(listOf(text, call()), plan))
        assertTrue(runCatching { formInput(listOf(text), plan) }.exceptionOrNull() is RadioFormError)
    }
    @Test fun rejectUnexpectedOrDuplicateCalls() {
        for (parts in listOf(listOf(call("emit_talk_beats")), listOf(call(), call()), listOf(call(input = " ")))) {
            val error = runCatching { formInput(parts, plan) }.exceptionOrNull()
            assertTrue(error is RadioFormError)
            assertFalse(error?.message.orEmpty().contains("茶"))
        }
    }
    @Test fun captureBeats() {
        val name = "emit_talk_beats"
        val input = """{"beats":[{"text":"口播"}]}"""
        assertEquals(input, formInput(listOf(call(name, input)), name))
    }
}
