package org.jellyfin.androidtv.betts

import androidx.annotation.DrawableRes
import kotlinx.coroutines.flow.MutableStateFlow
import org.jellyfin.androidtv.R
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The looks Betts.TV can wear. Dates match seasons.json in the betts-tv-theme repository and
 * include both ends. The first match wins and [THEATRE] is the everyday look.
 */
enum class BettsSeason(
	@DrawableRes val logo: Int,
	val greeting: String?,
	private val from: Int?,
	private val to: Int?,
) {
	NEW_YEAR(R.drawable.betts_logo_newyear, "Happy New Year from Betts.TV", 1231, 101),
	CHRISTMAS(R.drawable.betts_logo_christmas, "Happy holidays from Betts.TV", 1201, 1230),
	THEATRE(R.drawable.betts_logo_theatre, null, null, null);

	private fun includes(date: LocalDate): Boolean {
		if (from == null || to == null) return false
		val day = date.monthValue * 100 + date.dayOfMonth
		return if (from <= to) day in from..to else day >= from || day <= to
	}

	companion object {
		/** Set from the sign-in screen to look at another season. Null follows the calendar. */
		val preview = MutableStateFlow<BettsSeason?>(null)

		fun on(date: LocalDate): BettsSeason = entries.firstOrNull { it.includes(date) } ?: THEATRE

		fun showNextPreview() {
			val current = preview.value
			preview.value = if (current == null) entries.first() else entries.getOrNull(current.ordinal + 1)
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
