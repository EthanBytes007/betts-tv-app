package org.jellyfin.androidtv.betts

import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStreamType

/** What to ask the server for: a picture size, and the megabits per second that it takes. */
data class BettsStream(val quality: BettsQuality, val megabits: Float) {
	/** The original may use what it needs. */
	val limit get() = if (quality == BettsQuality.ORIGINAL) BettsQuality.ORIGINAL.megabits.toFloat() else megabits
}

/** The picture of a file on the server, which decides what there is to pick from. */
@Suppress("MagicNumber")
data class BettsPicture(val width: Int, val height: Int, val megabits: Float?) {
	data class Option(val quality: BettsQuality, val label: String)

	/** Videos from a phone may stand upright. */
	private val long = maxOf(width, height)
	private val short = minOf(width, height)

	/** The closest size in the list. Wide movies have fewer lines and old shows are narrow, so either side counts. */
	val quality = when {
		long > 2600 || short > 1500 -> BettsQuality.UHD
		long > 1400 || short > 800 -> BettsQuality.FULL_HD
		long > 1000 || short > 580 -> BettsQuality.HD
		long > 660 || short > 400 -> BettsQuality.SD
		else -> BettsQuality.LOW
	}

	private val isBetween = quality == BettsQuality.FULL_HD && (long > 2200 || short > 1200)

	val label = when {
		long > 6000 -> "8K"
		isBetween -> "1440p"
		quality == BettsQuality.SD && short > 500 -> "576p"
		quality == BettsQuality.LOW && short in 1..300 -> "240p"
		else -> quality.label
	}

	/**
	 * Only what this file can give. Its own size is there a second time when the file is much heavier
	 * than that size needs, such as a Blu-ray copy.
	 */
	fun options(saved: String?): List<Option> = buildList {
		add(Option(BettsQuality.AUTO, BettsQuality.AUTO.label))
		add(Option(BettsQuality.ORIGINAL, "${BettsQuality.ORIGINAL.label} ($label)"))
		if (isBetween) add(Option(quality, quality.label))
		else if (isHeavierThan(saved)) add(Option(quality, "$label, less data"))
		BettsQuality.entries.filter { it > quality }.forEach { add(Option(it, it.label)) }
	}

	private fun isHeavierThan(saved: String?): Boolean {
		val allowed = if (BettsQuality.of(saved) == quality) BettsQuality.megabits(saved) else quality.megabits.toFloat()
		return megabits != null && megabits > allowed * 1.25f
	}

	/** The option that a saved quality means for this file. Asking for more than there is gives the original. */
	fun picked(saved: String?): BettsQuality = BettsQuality.of(saved).let { wanted ->
		if (options(saved).any { it.quality == wanted }) wanted else BettsQuality.ORIGINAL
	}

	fun original() = BettsStream(BettsQuality.ORIGINAL, megabits ?: quality.megabits.toFloat())

	/** What to play for a saved quality other than Auto. */
	fun stream(saved: String?): BettsStream = when (val picked = picked(saved)) {
		BettsQuality.AUTO, BettsQuality.ORIGINAL -> original()
		else -> BettsStream(picked, BettsQuality.megabits(saved))
	}

	/** The best that a connection can keep up with. The original goes first, since the server then has nothing to convert. */
	fun best(speed: Float): BettsStream {
		val original = original()
		if (speed >= original.megabits * 1.15f) return original

		// The rest is for the peaks, and for whoever else is online
		val usable = speed * 0.75f
		val fits = leastFor.entries.firstOrNull { (quality, least) -> quality >= this.quality && usable >= least }?.key ?: BettsQuality.LOW
		return BettsStream(fits, usable.coerceIn(LEAST, fits.megabits.toFloat()))
	}

	companion object {
		private const val LEAST = 0.4f

		/** With less than this a smaller picture looks better, and the server would make it smaller itself. */
		private val leastFor = linkedMapOf(
			BettsQuality.UHD to 36f, BettsQuality.FULL_HD to 7f, BettsQuality.HD to 3.3f, BettsQuality.SD to 1.2f,
		)

		fun of(source: MediaSourceInfo?): BettsPicture? {
			val video = source?.mediaStreams?.firstOrNull { it.type == MediaStreamType.VIDEO } ?: return null
			val bits = source.bitrate ?: video.bitRate
			return BettsPicture(video.width ?: return null, video.height ?: return null, bits?.takeIf { it > 0 }?.let { it / 1_000_000f })
		}
	}
}
