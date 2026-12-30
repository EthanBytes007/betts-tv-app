package org.jellyfin.androidtv.betts

/** When to go on with another version of what is playing. Everything is in milliseconds. */
@Suppress("MagicNumber")
object BettsHandoverTiming {
	enum class Step { WAIT, GO, AGAIN }

	/** With less than this ready to play, the connection is too slow to load two versions at once. */
	const val LITTLE = 20_000L

	/** Converted video comes in pieces of this length. Starting at the beginning of one is the quickest. */
	private const val PIECE = 3_000L

	/** The place to change at. Far enough away to get ready, but before what is loaded runs out. */
	@JvmStatic
	fun place(position: Long, ahead: Long, isMoving: Boolean, converts: Boolean): Long {
		if (!isMoving) return position
		val most = if (ahead < LITTLE) 10_000L else 6_000L
		val place = position + (ahead - 1_500).coerceIn(1_500, most)
		if (!converts) return place
		val before = place / PIECE * PIECE
		val after = before + PIECE
		return when {
			after - position <= ahead - 1_000 -> after
			before - position >= 1_500 -> before
			else -> place
		}
	}

	/** Whether to change now that the version for [place] is ready. It has to be [place] itself, since only that is loaded. */
	@JvmStatic
	fun step(position: Long, place: Long, isMoving: Boolean): Step = when {
		position in place - 40..place + 500 -> Step.GO
		isMoving && position < place && place - position < 20_000 -> Step.WAIT
		else -> Step.AGAIN
	}
}
