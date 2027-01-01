package org.jellyfin.androidtv.betts

/**
 * The speed of a download. A connection needs a moment to get going, so only the second half of the time counts.
 * One thread downloads while another may already want to know.
 */
class BettsMeter {
	private val times = ArrayList<Long>()
	private val totals = ArrayList<Long>()

	val duration: Long @Synchronized get() = if (times.isEmpty()) 0 else times.last() - times.first()

	val total: Long @Synchronized get() = totals.lastOrNull() ?: 0

	/** [bytes] more arrived at [now], in milliseconds. */
	@Synchronized
	fun add(now: Long, bytes: Int) {
		times.add(now)
		totals.add(total + bytes)
	}

	/** Megabits per second, or null when too little arrived to say. */
	val megabits: Float?
		@Synchronized get() {
			if (duration <= 0) return null
			val middle = times.first() + duration / 2
			val from = times.indexOfLast { it <= middle }
			return (totals.last() - totals[from]) * BITS / (times.last() - times[from]) / THOUSAND
		}

	private companion object {
		const val BITS = 8f
		const val THOUSAND = 1000f
	}
}
