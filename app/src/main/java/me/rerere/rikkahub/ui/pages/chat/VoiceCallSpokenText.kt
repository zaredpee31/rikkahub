package me.rerere.rikkahub.ui.pages.chat

import me.rerere.rikkahub.utils.extractQuotedContentAsText
import me.rerere.rikkahub.utils.removeBracketedContent
import me.rerere.rikkahub.utils.stripMarkdown

internal fun prepareVoiceCallSpokenText(
    reply: String,
    onlyReadQuoted: Boolean,
    onlyReadOutsideBrackets: Boolean,
): String {
    val fullFallback = reply.stripMarkdown().trim()
    if (fullFallback.isBlank()) return ""
    val scopedSource = if (onlyReadQuoted) {
        reply.extractQuotedContentAsText() ?: reply
    } else {
        reply
    }
    val scopedFallback = scopedSource.stripMarkdown().trim()
    val afterBrackets = if (onlyReadOutsideBrackets) {
        scopedSource.removeBracketedContent() ?: scopedSource
    } else {
        scopedSource
    }
    val cleaned = afterBrackets.stripMarkdown().trim()
    return when {
        cleaned.isNotBlank() && cleaned.any { it.isLetterOrDigit() } -> cleaned
        onlyReadQuoted && scopedFallback.isNotBlank() -> scopedFallback
        scopedFallback.isNotBlank() && scopedFallback.any { it.isLetterOrDigit() } -> scopedFallback
        else -> fullFallback
    }
}
