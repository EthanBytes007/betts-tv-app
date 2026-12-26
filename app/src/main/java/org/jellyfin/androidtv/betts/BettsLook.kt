package org.jellyfin.androidtv.betts

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.extensions.brandingApi
import timber.log.Timber
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** The colors a Betts.TV look is made of. The names match the settings at the top of the web theme. */
data class BettsPalette(
	val accent: Color,
	val onAccent: Color,
	val lamp: Color,
	val background: Color,
	val glow: Color,
	val surface: Color,
	val blank: Color,
) {
	companion object {
		val THEATRE = BettsPalette(
			accent = Color(0xFFFFF8EC),
			onAccent = Color(0xFF160A0B),
			lamp = Color(0xFFF0B95A),
			background = Color(0xFF0A0607),
			glow = Color(0xFF35101A),
			surface = Color(0xFF1F1315),
			blank = Color(0xFF4D383B),
		)

		/** Used by every holiday, as on the web. */
		val HOLIDAY = BettsPalette(
			accent = Color.White,
			onAccent = Color.Black,
			lamp = Color(0xFFFFC46B),
			background = Color(0xFF06080C),
			glow = Color(0xFF182236),
			surface = Color(0xFF161B25),
			blank = Color(0xFF48484C),
		)
	}
}

/**
 * The colors on show. The app comes with the Betts.TV colors, then follows two outside sources:
 *
 * - the server's Custom CSS (Dashboard > Branding), for the everyday colors
 * - seasons.json in the betts-tv-theme repository, for holiday dates and greetings
 *
 * Only colors, dates and greetings are read. Anything missing or unreadable keeps its built-in value,
 * and the last good copy is remembered for the next start.
 */
object BettsLook {
	private const val SEASONS_URL = "https://raw.githubusercontent.com/EthanBytes007/betts-tv-theme/main/seasons.json"
	private const val STORE = "betts_look"
	private const val KEY_CSS = "css"
	private const val KEY_SEASONS = "seasons"
	private const val TIMEOUT_MS = 8_000
	private const val MAX_SEASONS_LENGTH = 20_000

	var theatre by mutableStateOf(BettsPalette.THEATRE)
		private set

	val palette get() = if (BettsSeason.now() == BettsSeason.THEATRE) theatre else BettsPalette.HOLIDAY

	/** Brings back what was read last time, so the first screen already has the right look. */
	fun restore(context: Context) {
		val store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
		theatre = paletteFromCss(store.getString(KEY_CSS, null).orEmpty())
		store.getString(KEY_SEASONS, null)?.let(BettsSeason::readSchedule)
	}

	suspend fun refresh(context: Context, api: ApiClient) = withContext(Dispatchers.IO) {
		val store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)

		try {
			val settings = cssSettings(api.brandingApi.getBrandingOptions().content.customCss.orEmpty())
			// Kept as the short list of settings instead of the whole theme
			val css = settings.entries.joinToString("\n") { (name, value) -> "--tv-$name: $value;" }
			store.edit { putString(KEY_CSS, css) }
			theatre = paletteFromCss(css)
		} catch (err: ApiClientException) {
			Timber.w(err, "Unable to read the theme colors from the server")
		}

		try {
			val connection = URL(SEASONS_URL).openConnection() as HttpURLConnection
			connection.connectTimeout = TIMEOUT_MS
			connection.readTimeout = TIMEOUT_MS
			try {
				if (connection.responseCode == HttpURLConnection.HTTP_OK) {
					val json = connection.inputStream.bufferedReader().use { it.readText() }
					if (json.length < MAX_SEASONS_LENGTH && BettsSeason.readSchedule(json)) store.edit { putString(KEY_SEASONS, json) }
				}
			} finally {
				connection.disconnect()
			}
		} catch (err: IOException) {
			Timber.w(err, "Unable to read the holiday dates")
		}
	}
}

private val CSS_SETTING = Regex("""--tv-(accent|on-accent|lamp|bg|bg-glow|surface|blank)\s*:\s*([^;}]+)[;}]""")
private val CSS_COMMENT = Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL)
private val HEX_COLOR = Regex("""#([0-9a-fA-F]{3}|[0-9a-fA-F]{6})""")

/** The theme's color settings. When one is set twice the last wins, as in a browser. */
fun cssSettings(css: String): Map<String, String> = CSS_SETTING.findAll(css.replace(CSS_COMMENT, ""))
	.associate { it.groupValues[1] to it.groupValues[2].trim() }
	.filterValues { HEX_COLOR.matches(it) }

fun paletteFromCss(css: String): BettsPalette {
	val settings = cssSettings(css)
	fun color(name: String, fallback: Color) = settings[name]?.let(::hexColor) ?: fallback
	val base = BettsPalette.THEATRE

	return BettsPalette(
		accent = color("accent", base.accent),
		onAccent = color("on-accent", base.onAccent),
		lamp = color("lamp", base.lamp),
		background = color("bg", base.background),
		glow = color("bg-glow", base.glow),
		surface = color("surface", base.surface),
		blank = color("blank", base.blank),
	)
}

@Suppress("MagicNumber")
private fun hexColor(value: String): Color {
	val digits = value.removePrefix("#")
	val full = if (digits.length == 3) digits.map { "$it$it" }.joinToString("") else digits
	return Color(0xFF000000 or full.toLong(16))
}
