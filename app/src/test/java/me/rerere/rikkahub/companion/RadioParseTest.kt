package me.rerere.rikkahub.companion

import org.junit.Assert.*
import org.junit.Test

class RadioParseTest {

    @Test
    fun `plain JSON parses correctly`() {
        val raw = """{"subject":"量子纠缠","angle":"角度","points":[{"title":"EPR","content":"内容"}]}"""
        val outline = readRadioObject<Outline>(raw)
        assertNotNull(outline)
        assertEquals("量子纠缠", outline!!.subject)
        assertEquals(1, outline.points.size)
    }

    @Test
    fun `JSON wrapped in code fence parses correctly`() {
        val raw = """```json
{"subject":"量子纠缠","angle":"角度","points":[{"title":"EPR","content":"内容"}]}
```"""
        val outline = readRadioObject<Outline>(raw)
        assertNotNull("code-fenced JSON should parse", outline)
        assertEquals("量子纠缠", outline!!.subject)
    }

    @Test
    fun `JSON with preceding text parses correctly`() {
        val raw = """好的，这是提纲：
{"subject":"量子纠缠","angle":"角度","points":[{"title":"EPR","content":"内容"}]}"""
        val outline = readRadioObject<Outline>(raw)
        assertNotNull("JSON with preamble should parse", outline)
        assertEquals("量子纠缠", outline!!.subject)
    }

    @Test
    fun `malformed JSON returns null`() {
        val raw = "这不是JSON"
        assertNull(readRadioObject<Outline>(raw))
    }

    @Test
    fun `empty response returns null`() {
        assertNull(readRadioObject<Outline>(""))
    }

    @Test
    fun `beats JSON with code fence parses correctly`() {
        val raw = """```json
{"beats":[{"text":"第一段口播"},{"text":"第二段口播"}]}
```"""
        val parts = readRadioObject<Parts>(raw)
        assertNotNull("beats with code fence should parse", parts)
        assertEquals(2, parts!!.beats.size)
        assertEquals("第一段口播", parts.beats[0].text)
    }

    @Test
    fun `nested objects with multiple points`() {
        val raw = """{"subject":"咖啡","angle":"从种子到杯子","points":[{"title":"产地","content":"埃塞"},{"title":"烘焙","content":"浅中深"},{"title":"冲煮","content":"手冲"}]}"""
        val outline = readRadioObject<Outline>(raw)
        assertNotNull(outline)
        assertEquals(3, outline!!.points.size)
    }

    @Test
    fun `outline with extra name field parses via ignoreUnknownKeys`() {
        val raw = """{"name":"《想不通的事》","subject":"工作的意义","angle":"角度","points":[{"title":"点一","content":"内容"}],"leads":["孔子"]}"""
        val outline = readRadioObject<Outline>(raw)
        assertNotNull(outline)
        assertEquals("工作的意义", outline!!.subject)
        assertEquals(listOf("孔子"), outline.leads)
    }
}
