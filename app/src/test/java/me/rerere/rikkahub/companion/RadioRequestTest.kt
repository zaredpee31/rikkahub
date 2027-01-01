package me.rerere.rikkahub.companion

import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class RadioRequestTest {
    @Test fun streamOnce() = runBlocking {
        var calls = 0
        val result = radioRequest(true, { calls++; listOf("{", "\"points\":[]", "}").joinToString("") }, { error("second request") })
        assertEquals("{\"points\":[]}", result)
        assertEquals(1, calls)
    }
    @Test fun explicitNonStreaming() = runBlocking {
        assertEquals("ok", radioRequest(false, { error("unexpected") }, { "ok" }))
    }
    @Test fun failedStreamNeverReplays() = runBlocking {
        var extra = 0
        val e = runCatching { radioRequest(true, { throw SocketTimeoutException("sensitive") }, { extra++; "ok" }) }.exceptionOrNull()
        assertEquals(0, extra)
        assertEquals("网络超时", (e as RadioRequestFailure).category)
    }
    @Test fun providerDetailsAreNotShown() = runBlocking {
        val e = runCatching { radioRequest(false, { "" }, { error("Failed to get response: 504 sensitive") }) }.exceptionOrNull()
        assertEquals("网关超时 HTTP 504", (e as RadioRequestFailure).category)
        assertNull(e.cause)
    }
    @Test fun cancellationNotAnError() = runBlocking {
        val e = runCatching { radioRequest(true, { throw CancellationException() }, { "ok" }) }.exceptionOrNull()
        assertTrue(e is CancellationException)
    }
    @Test fun rejectBlank() = runBlocking {
        val e = runCatching { radioRequest(true, { " " }, { "ok" }) }.exceptionOrNull()
        assertEquals("模型返回空内容", (e as RadioRequestFailure).category)
    }
    @Test fun nestedNetworkFailure() = runBlocking {
        val e = runCatching { radioRequest(true, { throw RuntimeException(UnknownHostException("private")) }, { "ok" }) }.exceptionOrNull()
        assertEquals("地址解析失败", (e as RadioRequestFailure).category)
    }
}
