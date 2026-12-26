package me.rerere.rikkahub.companion

// A caption is keyed to one audio unit, never to completion of the language model request.
internal data class RadioCaption(val id: Long, val text: String, val listener: Boolean)

internal object RadioSentences {
    private val end = Regex("[。！？!?…]+[”’」』）)]*|[.]+(?=\\s|$)|\\n+")
    fun split(text: String): List<String> {
        val rows = mutableListOf<String>()
        var start = 0
        for (match in end.findAll(text)) {
            val stop = match.range.last + 1
            val sentence = text.substring(start, stop).trim()
            if (sentence.isNotBlank()) rows.add(sentence)
            start = stop
        }
        text.substring(start).trim().takeIf { it.isNotBlank() }?.let { rows.add(it) }
        return rows
    }
    // Some providers expose duration but no word timestamps. Weight sentences within this chunk only.
    fun visible(lines: List<String>, fraction: Double): Int {
        if (lines.isEmpty()) return 0
        val where = fraction.coerceIn(0.0, 1.0) * lines.sumOf { it.length }
        var end = 0
        for ((index, line) in lines.withIndex()) {
            end += line.length
            if (where < end) return index + 1
        }
        return lines.size
    }
}
