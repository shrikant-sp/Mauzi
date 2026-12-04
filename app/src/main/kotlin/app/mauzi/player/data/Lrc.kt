package app.mauzi.player.data

data class LrcLine(val timeMs: Long, val text: String)

/** Reads synced lyrics in the common .lrc format, e.g. "[01:23.45] some words". */
object Lrc {
    private val timeTag = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?\]""")

    fun parse(text: String): List<LrcLine> {
        val lines = mutableListOf<LrcLine>()
        for (raw in text.lines()) {
            val tags = timeTag.findAll(raw).toList()
            if (tags.isEmpty()) continue
            val content = raw.substring(tags.last().range.last + 1).trim()
            for (tag in tags) {
                val minutes = tag.groupValues[1].toLong()
                val seconds = tag.groupValues[2].toLong()
                val fraction = tag.groupValues[3]
                val millis = if (fraction.isEmpty()) 0L else fraction.padEnd(3, '0').take(3).toLong()
                lines += LrcLine(minutes * 60_000 + seconds * 1_000 + millis, content)
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    /** Index of the line that should be highlighted at this playback position, or -1. */
    fun currentIndex(lines: List<LrcLine>, positionMs: Long): Int {
        var index = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= positionMs) index = i else break
        }
        return index
    }
}
