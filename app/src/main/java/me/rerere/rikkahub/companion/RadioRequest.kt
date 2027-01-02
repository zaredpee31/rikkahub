package me.rerere.rikkahub.companion

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

// Only a locally chosen category and elapsed time may reach the radio card.
internal class RadioFormError(val label: String) : Exception(label)
internal class RadioRequestFailure(val category: String, val seconds: Long) : Exception(category)

private fun category(e: Exception): String {
    val chain = generateSequence<Throwable>(e) { it.cause }.take(6).toList()
    for (cause in chain) {
        when (cause) {
            is SocketTimeoutException, is TimeoutCancellationException -> return "网络超时"
            is UnknownHostException -> return "地址解析失败"
            is SSLException -> return "安全连接失败"
        }
        val detail = cause.message.orEmpty().take(512)
        val code = Regex("""(?i)^(?:Failed to get response: |HTTP(?:/\S+)? |HTTP error: |status code: ?)([45]\d\d)\b""").find(detail)?.groupValues?.get(1)
        if (code != null) return when (code) {
            "401", "403" -> "访问被拒 HTTP $code"
            "429" -> "请求受限 HTTP 429"
            "504", "524" -> "网关超时 HTTP $code"
            else -> "HTTP $code"
        }
    }
    return when {
        chain.any { it is IOException } -> "连接中断"
        chain.any { it.javaClass.simpleName == "HttpException" } -> "服务端报错"
        chain.any { it is IllegalArgumentException } -> "请求或响应格式异常"
        else -> "模型请求异常"
    }
}

// No automatic switch to a second paid request if a stream fails part way through.
internal suspend fun radioRequest(
    streaming: Boolean,
    stream: suspend () -> String,
    whole: suspend () -> String,
): String {
    val began = System.nanoTime()
    fun elapsed() = (System.nanoTime() - began) / 1_000_000_000L
    val result = try {
        if (streaming) stream() else whole()
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        if (e is CancellationException && e !is TimeoutCancellationException) throw e
        if (e is RadioFormError) throw e
        throw RadioRequestFailure(category(e), elapsed())
    }
    currentCoroutineContext().ensureActive()
    if (result.isBlank()) throw RadioRequestFailure("模型返回空内容", elapsed())
    return result
}
