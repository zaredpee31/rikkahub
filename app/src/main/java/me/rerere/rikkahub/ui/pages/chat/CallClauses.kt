// SPDX-License-Identifier: AGPL-3.0
// AC adaptation 2027-01-01 of Orbis@2700785 VoiceStreamingSentenceChunker / FastVoiceCallPolicy.
// Keep a prefix of public assistant text only; never queue private or tool markup for TTS.
package me.rerere.rikkahub.ui.pages.chat

internal class CallClauses {
    private var sent = ""
    private val hidden = Regex("""(?is)<(think|thinking|trace|tool_call|analysis)\b[^>]*>.*?</\1\s*>""")
    private val control = Regex("""\[(?:表情|语音|骰子|崽崽)(?::[^\]]*)?\]""")

    fun drain(snapshot: String, final: Boolean = false): List<String> {
        // A partly received tag (even a single '<') is never a speakable suffix.
        val public = hidden.replace(snapshot, "").substringBefore('<')
        val text = control.replace(public, "").trimStart()
        if (!text.startsWith(sent)) return emptyList() // retry or rewrite: never replay an accepted prefix
        val out = mutableListOf<String>()
        var bracket = false
        for (i in sent.length until text.length) {
            val c = text[i]
            if (c == '[') bracket = true
            if (c == ']') bracket = false
            if (bracket) continue
            val limit = if (sent.isEmpty()) 6 else 48
            if (c in "。！？!?；;\n" || (i + 1 - sent.length >= limit && c in "，,：:")) {
                val part = text.substring(sent.length, i + 1).trim()
                if (part.any { it.isLetterOrDigit() }) {
                    out += part
                    sent = text.substring(0, i + 1)
                }
            }
        }
        if (final && !bracket) {
            text.drop(sent.length).trim().takeIf { tail -> tail.any { it.isLetterOrDigit() } }?.let { out += it }
            sent = text
        }
        return out
    }
}

// Only project a temporary request; never truncate the actual conversation or this call's turns.
internal fun <T> callWindow(history: List<T>, system: (T) -> Boolean, user: (T) -> Boolean): List<T> {
    var turns = 0
    for (i in history.indices.reversed()) {
        if (user(history[i]) && ++turns == 12) return history.take(i).filter(system) + history.drop(i)
    }
    return history
}

internal fun liveDuplex(headset: Boolean, echoEnabled: Boolean) = headset || echoEnabled
