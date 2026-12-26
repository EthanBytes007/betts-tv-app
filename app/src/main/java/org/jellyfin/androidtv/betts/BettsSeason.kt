package org.jellyfin.androidtv.betts

import androidx.annotation.DrawableRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jellyfin.androidtv.R
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The looks Betts.TV can wear. The built-in dates are used until seasons.json has been read, and
 * include both ends. The first match wins and [THEATRE] is the everyday look.
 */
enum class BettsSeason(
	private val id: String?,
	@DrawableRes val logo: Int,
	private val builtIn: Schedule?,
) {
	NEW_YEAR("newyear", R.drawable.betts_logo_newyear, Schedule(1231, 101, "Happy New Year from Betts.TV")),
	CHRISTMAS("christmas", R.drawable.betts_logo_christmas, Schedule(1201, 1230, "Happy holidays from Betts.TV")),
	THEATRE(null, R.drawable.betts_logo_theatre, null);

	/** First and last day as month * 100 + day. */
	data class Schedule(val from: Int, val to: Int, val greeting: String?)

	private val schedule get() = if (published.isEmpty()) builtIn else published[id]
	val greeting get() = (schedule ?: builtIn)?.greeting

	private fun includes(date: LocalDate): Boolean {
		val (from, to) = schedule ?: return false
		val day = date.monthValue * 100 + date.dayOfMonth
		return if (from <= to) day in from..to else day >= from || day <= to
	}

	companion object {
		/** Set from the sign-in screen to look at another season. Null follows the calendar. */
		val preview = MutableStateFlow<BettsSeason?>(null)

		/** Dates read from seasons.json. A season that is missing or switched off there isn't shown. */
		@Volatile
		private var published = emptyMap<String, Schedule>()

		fun on(date: LocalDate): BettsSeason = entries.firstOrNull { it.includes(date) } ?: THEATRE

		fun now(): BettsSeason = preview.value ?: on(LocalDate.now())

		fun showNextPreview() {
			val current = preview.value
			preview.value = if (current == null) entries.first() else entries.getOrNull(current.ordinal + 1)
		}

		/** Returns false, and changes nothing, when the file can't be understood. */
		fun readSchedule(json: String): Boolean = try {
			val seasons = Json.parseToJsonElement(json).jsonObject.getValue("seasons").jsonArray.map { it.jsonObject }
			fun day(value: JsonElement) = value.jsonArray.let { (month, day) -> month.jsonPrimitive.int * 100 + day.jsonPrimitive.int }
			published = seasons
				.filter { it["on"]?.jsonPrimitive?.boolean == true }
				.associate { season ->
					season.getValue("id").jsonPrimitive.content to Schedule(
						from = day(season.getValue("from")),
						to = day(season.getValue("to")),
						greeting = season["greeting"]?.jsonPrimitive?.contentOrNull,
					)
				}
				// Keeps "everything is switched off" apart from "nothing has been read"
				.ifEmpty { mapOf("" to Schedule(0, 0, null)) }
			true
		} catch (_: IllegalArgumentException) {
			false
		} catch (_: NoSuchElementException) {
			false
		} catch (_: IndexOutOfBoundsException) {
			false
		}

		internal fun forgetSchedule() {
			published = emptyMap()
		}
	}
}

/** Seconds until the next New Year. Zero or less on January 1st, counting away from midnight. */
fun secondsToNewYear(now: LocalDateTime): Float {
	val target = LocalDate.of(newYearFor(now), 1, 1).atStartOfDay()
	return Duration.between(now, target).toMillis() / 1000f
}

/** The year being counted down to, or the one that has just begun. */
fun newYearFor(now: LocalDateTime): Int =
	if (now.monthValue == 1 && now.dayOfMonth == 1) now.year else now.year + 1

fun newYearCountdown(now: LocalDateTime): String {
	val left = kotlin.math.ceil(secondsToNewYear(now)).toInt()
	val year = newYearFor(now)
	if (left <= 0) return "Welcome to $year"

	val days = left / 86_400
	val hours = left / 3_600 % 24
	val minutes = (left / 60 % 60).toString().padStart(2, '0')
	val seconds = (left % 60).toString().padStart(2, '0')
	return buildString {
		if (days > 0) append("${days}d ")
		if (days > 0 || hours > 0) append("${hours}h ")
		append("${minutes}m ${seconds}s until $year")
	}
}
