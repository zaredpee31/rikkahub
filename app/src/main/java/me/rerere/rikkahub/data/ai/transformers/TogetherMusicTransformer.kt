package me.rerere.rikkahub.data.ai.transformers

import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.companion.TogetherMusic
import me.rerere.ai.core.MessageRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object TogetherMusicTransformer : InputMessageTransformer {
    private val snapshots = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 100
    }
    override suspend fun transform(ctx: TransformerContext, messages: List<UIMessage>): List<UIMessage> {
        val text = withContext(Dispatchers.Main) {
            if (TogetherMusic.owner != ctx.assistant.id.toString() || !TogetherMusic.state.value.enabled) return@withContext ""
            val last = messages.lastOrNull { !it.isSynthetic && it.role == MessageRole.USER }
            val key = ctx.assistant.id.toString() + ":" + TogetherMusic.session + ":" + last?.id.toString()
            snapshots.getOrPut(key) { TogetherMusic.snapshot() }
        }
        return if (text.isBlank()) messages else messages.withTail(text)
    }
}
