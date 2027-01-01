package me.rerere.rikkahub.data.orbis.voice

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage

internal const val FAST_VOICE_CALL_DEFAULT_PRE_CALL_TURNS = 12

internal fun projectFastVoiceCallContext(
    messages: List<UIMessage>,
    preCallMaxTurns: Int = FAST_VOICE_CALL_DEFAULT_PRE_CALL_TURNS,
): List<UIMessage> {
    if (messages.isEmpty()) return messages
    val safeTurns = preCallMaxTurns.coerceAtLeast(0)
    val firstNonSystem = messages.indexOfFirst { it.role != MessageRole.SYSTEM }
    if (firstNonSystem < 0) return messages

    val leadingSystems = messages.take(firstNonSystem)
    val body = messages.drop(firstNonSystem)
    if (body.isEmpty()) return messages

    // AC keeps live turns separate from the pre-call snapshot (no stored call id).
    val callStartInBody = body.size
    val preCall = body.take(callStartInBody)
    val inCall = body.drop(callStartInBody)
    if (preCall.isEmpty()) return messages

    val trimmedPreCall = if (safeTurns == 0) {
        emptyList()
    } else {
        var userTurnsSeen = 0
        var keepFrom = 0
        for (i in preCall.indices.reversed()) {
            val msg = preCall[i]
            if (msg.role == MessageRole.USER) {
                userTurnsSeen++
                if (userTurnsSeen >= safeTurns) {
                    keepFrom = i
                    break
                }
            }
        }
        if (userTurnsSeen < safeTurns) {
            preCall
        } else {
            // Never start on an orphaned TOOL message or inside a tool continuation.
            while (keepFrom < preCall.size && preCall[keepFrom].role == MessageRole.TOOL) {
                keepFrom++
            }
            // If a leading ASSISTANT message has unattached context, advance to the next USER.
            while (keepFrom < preCall.size && preCall[keepFrom].role == MessageRole.ASSISTANT) {
                keepFrom++
            }
            preCall.drop(keepFrom)
        }
    }

    if (trimmedPreCall.size == preCall.size) return messages
    return leadingSystems + trimmedPreCall + inCall
}
