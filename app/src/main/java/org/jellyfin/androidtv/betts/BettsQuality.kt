package org.jellyfin.androidtv.betts

/**
 * The picture sizes people can pick. Each comes with the most data it may use, which is also what is saved,
 * so a number that was picked in an older version still works.
 */
@Suppress("MagicNumber")
enum class BettsQuality(val label: String, val megabits: String, val width: Int? = null, val height: Int? = null) {
	AUTO("Auto", "auto"),
	ORIGINAL("Original", "200"),
	UHD("4K", "80"),
	FULL_HD("1080p", "20", 1920, 1080),
	HD("720p", "8", 1280, 720),
	SD("480p", "3", 854, 480),
	LOW("360p", "1", 640, 360);

	companion object {
		/** The size that belongs to a saved number, also one from the old list. The old default was 100. */
		fun of(saved: String?): BettsQuality {
			if (saved == AUTO.megabits) return AUTO
			val megabits = saved?.toFloatOrNull() ?: return ORIGINAL
			return when {
				// "0" meant automatic once
				megabits < 0.01f || megabits >= 100f -> ORIGINAL
				megabits >= 25f -> UHD
				megabits >= 10f -> FULL_HD
				megabits >= 4f -> HD
				megabits >= 1.5f -> SD
				else -> LOW
			}
		}

		/** The most data a saved number allows. A lower number from the old list stays as low as it was. */
		fun megabits(saved: String?): Float = when (val quality = of(saved)) {
			AUTO, ORIGINAL -> ORIGINAL.megabits.toFloat()
			else -> saved?.toFloatOrNull() ?: quality.megabits.toFloat()
		}
	}
}
