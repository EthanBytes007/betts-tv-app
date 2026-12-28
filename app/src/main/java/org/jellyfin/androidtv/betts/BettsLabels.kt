package org.jellyfin.androidtv.betts

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind

/**
 * The words on the banner, such as "New Documentary", made from the library a title is in. The
 * wording is in settings.json on GitHub. The website follows the same rules in core/labels.js, and
 * both are tested against the same examples.
 */
data class BettsLabels(
	val size: Float = 1.3f,
	val movie: String = "New {library}",
	val episode: String = "New {library} Episode",
	val episodes: String = "{count} New {library} Episodes",
	/** Whole library names, in small letters, and what to call one thing from them. */
	val libraries: Map<String, String> = emptyMap(),
	/** Last words that don't follow the usual rules, in small letters. */
	val words: Map<String, String> = mapOf("movies" to "Movie"),
) {
	fun labelFor(item: BaseItemDto, library: String) = labelFor(
		library = library,
		isMovie = item.type == BaseItemKind.MOVIE,
		count = if (item.type == BaseItemKind.MOVIE || item.type == BaseItemKind.EPISODE) 1 else item.childCount ?: 1,
	)

	fun labelFor(library: String, isMovie: Boolean, count: Int): String {
		val one = one(library.trim())
		val wording = when {
			isMovie -> movie
			count > 1 -> episodes
			else -> episode
		}
		return wording
			.replace("{library}", if (isMovie) one.ifEmpty { "Movie" } else one)
			.replace("{count}", count.toString())
			.replace(SPACES, " ")
			.trim()
	}

	/** "Kids Movies" to "Kids Movie": only the last word changes. */
	private fun one(library: String): String {
		libraries[library.lowercase()]?.let { return it }
		val parts = library.split(SPACES)
		val last = parts.last()
		val changed = words[last.lowercase()] ?: when {
			ENDS_IN_IES.containsMatchIn(last) && last.length > 4 -> last.dropLast(3) + "y"
			ENDS_IN_S.containsMatchIn(last) && last.length > 3 -> last.dropLast(1)
			else -> last
		}
		return (parts.dropLast(1) + changed).joinToString(" ")
	}

	companion object {
		private val SPACES = Regex("""\s+""")
		private val ENDS_IN_IES = Regex("[^aeiou]ies$", RegexOption.IGNORE_CASE)
		private val ENDS_IN_S = Regex("[^s]s$", RegexOption.IGNORE_CASE)

		fun read(json: JsonObject?): BettsLabels {
			val standard = BettsLabels()
			fun text(name: String) = json?.get(name)?.jsonPrimitive?.contentOrNull
			fun list(name: String) = json?.get(name)?.jsonObject
				?.entries?.associate { (key, value) -> key.lowercase() to value.jsonPrimitive.content }

			return BettsLabels(
				size = json?.get("tv-size")?.jsonPrimitive?.doubleOrNull?.toFloat()?.coerceIn(0.5f, 3f) ?: standard.size,
				movie = text("movie") ?: standard.movie,
				episode = text("episode") ?: standard.episode,
				episodes = text("episodes") ?: standard.episodes,
				libraries = list("libraries") ?: standard.libraries,
				words = list("words") ?: standard.words,
			)
		}
	}
}
