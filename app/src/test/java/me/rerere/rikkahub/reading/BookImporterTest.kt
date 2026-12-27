package me.rerere.rikkahub.reading

import java.io.ByteArrayInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookImporterTest {
    @Test fun acceptsExactLimitAndStopsAtFirstExcessByte() {
        val bytes = ByteArray(8193) { it.toByte() }
        assertArrayEquals(bytes, BookImporter.readLimited(bytes.inputStream(), bytes.size))
        val input = ByteArrayInputStream(ByteArray(20000))
        val failure = runCatching { BookImporter.readLimited(input, bytes.size) }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertEquals(20000 - bytes.size - 1, input.available())
    }

    @Test fun preservesChapterAndFallbackRules() {
        val book = " 前言 \r\n第一卷\r第一章 标题\n 正文 \n\n第二章\r结尾"
        assertEquals(listOf("开篇" to "前言", "第一卷 第一章 标题" to "正文", "第二章" to "结尾"),
            BookImporter.split(book))
        assertTrue(BookImporter.split(" \r\n \t").isEmpty())
        assertEquals(listOf("第 1 部分" to "第一章\n第二章"), BookImporter.split("第一章\n第二章"))
        val part = "字".repeat(3000)
        assertEquals(listOf("第 1 部分" to "$part\n$part", "第 2 部分" to "末"),
            BookImporter.split(part + part + "末"))
    }
}
