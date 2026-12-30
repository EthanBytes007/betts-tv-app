package org.jellyfin.androidtv.betts

/** One part of what's new, such as the fixes. */
data class BettsNotes(val heading: String?, val lines: List<String>)

private const val BULLET = "•"

/** Reads release notes: a heading, then a line for each change that starts with •. Notes written as plain sentences work too. */
fun readNotes(notes: String?): List<BettsNotes> {
	val lines = notes.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }
	if (lines.none { it.startsWith(BULLET) }) return if (lines.isEmpty()) emptyList() else listOf(BettsNotes(null, lines))

	val parts = mutableListOf<BettsNotes>()
	for (line in lines) {
		if (!line.startsWith(BULLET)) parts += BettsNotes(line, emptyList())
		else {
			val last = parts.removeLastOrNull() ?: BettsNotes(null, emptyList())
			parts += last.copy(lines = last.lines + line.removePrefix(BULLET).trim())
		}
	}
	return parts
}
