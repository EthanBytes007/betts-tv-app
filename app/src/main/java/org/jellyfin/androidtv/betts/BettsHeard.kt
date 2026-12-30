package org.jellyfin.androidtv.betts

import java.text.Normalizer

/**
 * Turns what the TV heard into what to search for. The TV gives a few guesses, and the library's own
 * titles tell which one was meant and how it is written, such as "spider man" for "Spider-Man".
 */
@Suppress("MagicNumber")
object BettsHeard {
	private data class Word(val text: String, val start: Int, val end: Int)

	private val request = Regex("^(please )?(can you )?(search( for)?|look( for| up)|find( me)?|show me|play|put on|watch|i want to watch|open) ", RegexOption.IGNORE_CASE)
	private val ending = Regex(" (please|on betts( tv)?)$", RegexOption.IGNORE_CASE)
	private val numbers = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen")
		.withIndex().associate { (number, word) -> word to number.toString() } +
		mapOf("ii" to "2", "iii" to "3", "iv" to "4", "vi" to "6", "vii" to "7", "viii" to "8", "ix" to "9", "and" to "&")
	private val word = Regex("[\\p{L}\\p{N}'’]+|&")
	private val marks = Regex("[\\p{M}'’]")

	/** A title further from what was heard than this is another title. */
	private const val ALIKE = 0.8
	private const val SHORTEST = 5

	fun best(guesses: List<String>, titles: List<String>): String {
		val spoken = guesses.map { it.trim() }.filter { it.isNotEmpty() }
		if (spoken.isEmpty()) return ""
		// Titles such as "Play Misty for Me" start like a request, so the full words go first
		val asked = spoken + spoken.map(::withoutRequest).filter { it.isNotEmpty() }
		val known = titles.map { it to words(it) }

		for (guess in asked) known.firstOrNull { (_, title) -> joined(title) == joined(words(guess)) }?.let { return it.first }
		for (guess in asked) known.firstNotNullOfOrNull { (title, words) -> part(title, words, words(guess)) }?.let { return it }

		return asked.map(::withoutRequest).distinct().filter { joined(words(it)).length >= SHORTEST }
			.flatMap { guess -> known.map { (title, words) -> title to likeness(joined(words(guess)), joined(words)) } }
			.filter { it.second >= ALIKE }
			.maxByOrNull { it.second }?.first
			?: withoutRequest(spoken.first())
	}

	private fun withoutRequest(text: String) = text.replace(ending, "").replace(request, "").trim()

	private fun words(text: String) = word.findAll(text).map {
		val plain = Normalizer.normalize(it.value, Normalizer.Form.NFD).replace(marks, "").lowercase()
		Word(numbers[plain] ?: plain, it.range.first, it.range.last + 1)
	}.toList()

	private fun joined(words: List<Word>) = words.joinToString("") { it.text }

	/** The part of a title that was said, the way the title writes it. */
	private fun part(title: String, words: List<Word>, said: List<Word>): String? {
		if (said.isEmpty()) return null
		val first = words.windowed(said.size).indexOfFirst { some -> some.map { it.text } == said.map { it.text } }
		return if (first < 0) null else title.substring(words[first].start, words[first + said.size - 1].end)
	}

	private fun likeness(a: String, b: String): Double {
		val longest = maxOf(a.length, b.length)
		if (longest == 0 || minOf(a.length, b.length) < longest * ALIKE) return 0.0
		var row = IntArray(b.length + 1) { it }
		for (i in 1..a.length) {
			val next = IntArray(b.length + 1)
			next[0] = i
			for (j in 1..b.length) next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
			row = next
		}
		return 1.0 - row[b.length].toDouble() / longest
	}
}
