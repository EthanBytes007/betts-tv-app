package org.jellyfin.androidtv.betts

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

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
