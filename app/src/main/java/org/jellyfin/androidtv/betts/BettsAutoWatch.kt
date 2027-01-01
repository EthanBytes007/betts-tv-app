package org.jellyfin.androidtv.betts

/** Decides when Auto has to change something, from how much video is ready to play. Times are in milliseconds. */
@Suppress("MagicNumber")
class BettsAutoWatch {
	private data class Sample(val at: Long, val ahead: Long)

	private val samples = ArrayDeque<Sample>()

	/** Up to where the video was loaded at a moment. */
	private val loaded = ArrayDeque<Sample>()
	private var calmUntil = 0L
	private var stalledAt: Long? = null
	private var isFirstLoad = false
	private var lastStall: Long? = null
	private var riseAfter = 0L
	private var wait = FIRST_WAIT
	private var drops = 0
	private var vainTries = 0

	/** A title starts, or goes on in another quality. */
	fun starts(now: Long) {
		calm(now)
		stalledAt = null
		lastStall = null
		vainTries = 0
		riseAfter = maxOf(riseAfter, now + wait)
	}

	/** After a jump the video has to load first, which says nothing about the connection. */
	fun jumped(now: Long) = calm(now)

	private fun calm(now: Long) {
		calmUntil = now + 10_000
		samples.clear()
		loaded.clear()
		if (stalledAt != null) {
			stalledAt = now
			isFirstLoad = true
		}
	}

	/**
	 * Whether the connection doesn't keep up.
	 * [ahead] is how much is ready to play, [left] how much is still to come and [converts] whether the server makes another version.
	 */
	fun isSlow(now: Long, stalled: Boolean, ahead: Long, left: Long, converts: Boolean): Boolean {
		if (!stalled) stalledAt = null
		else if (stalledAt == null) {
			stalledAt = now
			isFirstLoad = now <= calmUntil
			if (!isFirstLoad) {
				val again = lastStall?.let { now - it < 60_000 } == true
				lastStall = now
				if (again) return true
			}
		}

		val waiting = stalledAt?.let { now - it } ?: 0L
		// Starting takes a while, more so when the server has to convert
		val patience = if (!isFirstLoad) 3_000 else if (converts) 30_000 else 15_000
		if (waiting > patience) return true
		if (now <= calmUntil) return false

		samples.addLast(Sample(now, ahead))
		while (samples.size > 1 && now - samples.first().at > 10_000) samples.removeFirst()
		val before = samples.first()
		return !stalled && now - before.at >= 8_000 && ahead < BettsHandoverTiming.LITTLE && left > ahead + 15_000 && ahead < before.ahead - 3_000
	}

	/** Every second, with the place in the title up to where it is loaded. */
	fun loadedTo(now: Long, end: Long) {
		loaded.addLast(Sample(now, end))
		while (loaded.size > 1 && now - loaded.first().at > 10_000) loaded.removeFirst()
	}

	/** Seconds of video that arrived per second lately. Below 1 the connection can't keep up. Null when it's too early to say. */
	fun loadRate(): Float? {
		val first = loaded.firstOrNull() ?: return null
		val last = loaded.last()
		if (last.at - first.at < 4_000) return null
		return (last.ahead - first.ahead).coerceAtLeast(0) / (last.at - first.at).toFloat()
	}

	/** Whether it's worth finding out if a better picture is possible. Says yes once per wait. */
	fun mayRise(now: Long, ahead: Long): Boolean {
		// This connection goes up and down, and a steady picture is worth more than a better one now and then
		if (drops >= MOST_DROPS) return false
		if (now < riseAfter || ahead < 20_000) return false
		riseAfter = now + wait
		return true
	}

	/**
	 * The connection wasn't good enough for a better picture. Finding that out takes data that the video needs too,
	 * so the next try takes longer each time.
	 */
	fun foundNothing(now: Long) {
		vainTries++
		riseAfter = now + (wait shl vainTries.coerceAtMost(4)).coerceAtMost(maxOf(wait, LONGEST_VAIN_WAIT))
	}

	/** Each time it had to go down, the next try takes longer, so that the picture doesn't keep changing. */
	fun wentDown(now: Long) {
		drops++
		wait = (wait * 2).coerceAtMost(LONGEST_WAIT)
		riseAfter = now + wait
	}

	private companion object {
		const val FIRST_WAIT = 45_000L
		const val MOST_DROPS = 2
		const val LONGEST_WAIT = 900_000L
		const val LONGEST_VAIN_WAIT = 360_000L
	}
}
