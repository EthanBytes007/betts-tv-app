package org.jellyfin.androidtv.betts

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.InputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/*
 * Everything that makes the app look like Betts.TV is data, kept in the betts-tv-theme repository.
 * This file describes that data and reads it. Nothing here knows about a particular holiday.
 * The format is explained in tv/README.md in that repository.
 */

/** Where a look's files are read from: the copy that comes with the app, or a newer one from GitHub. */
interface BettsFiles {
	/** Changes whenever the files do. */
	val version: String

	fun open(path: String): InputStream?
}

data class BettsPalette(
	val accent: Color,
	val onAccent: Color,
	val lamp: Color,
	val background: Color,
	val glow: Color,
	val surface: Color,
	val blank: Color,
) {
	/** Replaces the colors named in [settings], such as "bg" to "#0a0607". */
	fun with(settings: Map<String, String>): BettsPalette {
		fun color(name: String, fallback: Color) = settings[name]?.let(::parseColor) ?: fallback
		return BettsPalette(
			accent = color("accent", accent),
			onAccent = color("on-accent", onAccent),
			lamp = color("lamp", lamp),
			background = color("bg", background),
			glow = color("bg-glow", glow),
			surface = color("surface", surface),
			blank = color("blank", blank),
		)
	}

	companion object {
		/** Plain dark colors, for a look that leaves some out. */
		val PLAIN = BettsPalette(
			accent = Color.White,
			onAccent = Color.Black,
			lamp = Color.White,
			background = Color(0xFF0B0B0D),
			glow = Color(0xFF1C1C20),
			surface = Color(0xFF1A1A1E),
			blank = Color(0xFF45454A),
		)
	}
}

/** A holiday on a different date each year. */
@Suppress("MagicNumber")
enum class BettsHoliday {
	EASTER {
		/** The calendar rule for the first Sunday after the first full moon of spring. */
		override fun of(year: Int): LocalDate {
			val a = year % 19
			val b = year / 100
			val c = year % 100
			val d = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
			val e = (32 + 2 * (b % 4) + 2 * (c / 4) - d - c % 4) % 7
			val f = d + e - 7 * ((a + 11 * d + 22 * e) / 451) + 114
			return LocalDate.of(year, f / 31, f % 31 + 1)
		}
	},
	THANKSGIVING {
		override fun of(year: Int): LocalDate = LocalDate.of(year, 11, 1).with(TemporalAdjusters.dayOfWeekInMonth(4, DayOfWeek.THURSDAY))
	};

	abstract fun of(year: Int): LocalDate
}

/** Days before and after a holiday that moves, both included. */
data class BettsAround(val holiday: BettsHoliday, val from: Int, val to: Int) {
	operator fun contains(date: LocalDate) = ChronoUnit.DAYS.between(holiday.of(date.year), date) in from..to
}

/** First and last day as month * 100 + day, both included. [around] wins over them. */
data class BettsDates(val from: Int, val to: Int, val around: BettsAround? = null) {
	operator fun contains(date: LocalDate): Boolean {
		if (around != null) return date in around
		@Suppress("MagicNumber")
		val day = date.monthValue * 100 + date.dayOfMonth
		// The second half is for holidays that cross New Year
		return if (from <= to) day in from..to else day >= from || day <= to
	}
}

data class BettsLabel(val ticket: Boolean, val colors: List<Color>, val text: Color)

data class BettsSlide(val label: String?, val title: String, val button: String)

data class BettsLook(
	val id: String,
	/** What the theme picker calls it. */
	val name: String,
	/** Folder its pictures are in. */
	val folder: String,
	/** Version of the files it was read from. */
	val version: String,
	/** Null for the everyday look. */
	val dates: BettsDates?,
	/** Whether it comes on by itself. A look that is off can still be previewed. */
	val on: Boolean,
	val greeting: String?,
	val countdown: Boolean,
	val colors: BettsPalette,
	val logo: String?,
	/** For the home screen, when that has a different logo than the sign-in screen. */
	val homeLogo: String?,
	val label: BettsLabel,
	val slide: BettsSlide?,
	val page: List<BettsPiece>,
	val top: List<BettsPiece>,
	val home: List<BettsPiece>,
	val signIn: List<BettsPiece>,
)

data class BettsSettings(
	val name: String = "Betts.TV",
	/** Where a new TV connects by itself. Null asks for an address. */
	val server: String? = null,
	/** Whether everyone picks their profile each time the app starts. */
	val askProfile: Boolean = true,
	val bannerTitles: Int = 8,
	val bannerSeconds: Int = 9,
	val bannerRefreshMinutes: Int = 10,
	val labels: BettsLabels = BettsLabels(),
)

data class BettsCatalog(
	val settings: BettsSettings,
	val everyday: BettsLook,
	val seasons: List<BettsLook>,
) {
	val all get() = seasons + everyday

	fun on(date: LocalDate): BettsLook = seasons.firstOrNull { it.on && it.dates != null && date in it.dates } ?: everyday

	companion object {
		const val EVERYDAY = "everyday"

		/**
		 * Reads every look. With [check] it also makes sure that every picture is there, which takes longer.
		 *
		 * @throws IllegalArgumentException when any of the files is missing or has a mistake in it
		 */
		fun read(files: BettsFiles, check: Boolean = true): BettsCatalog = try {
			val list = files.json("seasons.json").getValue("seasons").jsonArray.map { it.jsonObject }
			BettsCatalog(
				settings = readSettings(files.json("settings.json")),
				everyday = readLook(files, EVERYDAY, "tv/everyday/", null, check),
				seasons = list.mapNotNull { season ->
					val id = season.getValue("id").jsonPrimitive.content
					require(id.all { it.isLetterOrDigit() || it == '-' || it == '_' }) { "Season id $id" }
					val folder = "seasons/$id/tv/"
					// A holiday that only the web theme has is left out
					if (files.open("${folder}look.json")?.use { true } == true) readLook(files, id, folder, season, check) else null
				},
			)
		} catch (err: NoSuchElementException) {
			throw IllegalArgumentException("Something is missing", err)
		} catch (err: IndexOutOfBoundsException) {
			throw IllegalArgumentException("A list is too short", err)
		}
	}
}

private fun BettsFiles.json(path: String): JsonObject {
	val stream = requireNotNull(open(path)) { "$path is missing" }
	return Json.parseToJsonElement(stream.use { it.readBytes().decodeToString() }).jsonObject
}

@Suppress("MagicNumber")
private fun readSettings(json: JsonObject): BettsSettings {
	val banner = json["banner"]?.jsonObject
	val standard = BettsSettings()
	return BettsSettings(
		name = json.text("name") ?: standard.name,
		askProfile = json["ask-profile"]?.jsonPrimitive?.booleanOrNull ?: standard.askProfile,
		server = json.text("server")?.trim()?.takeIf { it.isNotEmpty() },
		bannerTitles = (banner.whole("titles") ?: standard.bannerTitles).coerceIn(1, 20),
		bannerSeconds = (banner.whole("seconds") ?: standard.bannerSeconds).coerceIn(3, 120),
		bannerRefreshMinutes = (banner.whole("refreshMinutes") ?: standard.bannerRefreshMinutes).coerceIn(1, 1440),
		labels = BettsLabels.read(json["label"]?.jsonObject),
	)
}

private fun readLook(files: BettsFiles, id: String, folder: String, season: JsonObject?, check: Boolean): BettsLook {
	val json = files.json("${folder}look.json")
	val colors = json["colors"]?.jsonObject.orEmpty().mapValues { it.value.jsonPrimitive.content }
	val label = json["label"]?.jsonObject
	val slide = json["slide"]?.jsonObject
	fun pieces(name: String) = json[name]?.jsonArray.orEmpty().mapNotNull { BettsPiece.read(it.jsonObject) }

	return BettsLook(
		id = id,
		name = json.text("name") ?: id.replace('-', ' ').replace('_', ' ').replaceFirstChar { it.uppercase() },
		folder = folder,
		version = files.version,
		dates = season?.let { BettsDates(readDay(it.getValue("from")), readDay(it.getValue("to")), readAround(it["around"]?.jsonObject)) },
		on = season?.get("on")?.jsonPrimitive?.booleanOrNull ?: true,
		greeting = season.text("greeting"),
		countdown = json["countdown"]?.jsonPrimitive?.booleanOrNull ?: false,
		colors = BettsPalette.PLAIN.with(colors),
		logo = json.text("logo"),
		homeLogo = json.text("home-logo"),
		label = BettsLabel(
			ticket = label.text("shape") == "ticket",
			colors = label?.get("colors")?.jsonArray?.map { it.color() }?.takeIf { it.isNotEmpty() } ?: listOf(Color(0x33FFFFFF)),
			text = label?.get("text")?.color() ?: Color.White,
		),
		slide = slide?.let { BettsSlide(it.text("label"), it.getValue("title").jsonPrimitive.content, it.text("button") ?: "See what's new") },
		page = pieces("page"),
		top = pieces("top"),
		home = pieces("home"),
		signIn = pieces("signin"),
	).also { look ->
		// A missing picture is a mistake too
		val pictures = listOfNotNull(look.logo, look.homeLogo) + (look.page + look.top + look.home + look.signIn).flatMap { it.pictures }
		pictures.forEach { name ->
			require(PICTURE_NAME.matches(name)) { "Picture name $name" }
			if (check) requireNotNull(files.open(folder + name)) { "$folder$name is missing" }.close()
		}
	}
}

/** Null for a holiday this version of the app doesn't know, which uses its fixed dates instead. */
private fun readAround(json: JsonObject?): BettsAround? {
	val holiday = BettsHoliday.entries.firstOrNull { it.name.equals(json.text("day"), ignoreCase = true) } ?: return null
	return BettsAround(holiday, json.whole("from") ?: 0, json.whole("to") ?: 0)
}

@Suppress("MagicNumber")
private fun readDay(value: JsonElement): Int {
	val (month, day) = value.jsonArray.map { it.jsonPrimitive.int }
	require(month in 1..12 && day in 1..31) { "Date $month/$day" }
	return month * 100 + day
}

private val PICTURE_NAME = Regex("""[\w-]+\.(webp|png|jpg)""")

// ---------- The pieces a scene is made of ----------

typealias Stops = List<Pair<Float, Color>>

/** A number that stays put, or fades between two values. */
data class Span(val from: Float, val to: Float) {
	fun at(share: Float) = from + (to - from) * share
}

data class Area(val x: Float, val y: Float, val width: Float, val height: Float)

sealed interface BettsPiece {
	val pictures: List<String> get() = emptyList()

	/** False for something that can be drawn once and left alone. */
	val moves: Boolean get() = true

	data class Gradient(val stops: Stops) : BettsPiece {
		override val moves get() = false
	}

	data class Glow(val x: Float, val y: Float, val size: Float, val stops: Stops, val opacity: Span, val every: Float) : BettsPiece {
		override val moves get() = opacity.from != opacity.to
	}

	/** Draws itself in from left to right. */
	data class Wipe(val wait: Float, val seconds: Float)

	data class Picture(val src: String, val box: Area, val opacity: Span, val every: Float, val sway: Float, val fadeIn: Float, val wipe: Wipe?, val wave: Float) : BettsPiece {
		override val pictures get() = listOf(src)
		override val moves get() = opacity.from != opacity.to || sway != 0f || fadeIn > 0f || wipe != null || wave > 0f
	}

	data class Blink(val src: List<String>, val box: Area, val every: Float) : BettsPiece {
		override val pictures get() = src
	}

	data class Fall(
		val count: Int,
		val size: Span,
		val speed: Span,
		val sway: Float,
		val opacity: Span,
		val color: Color,
		val src: String?,
		val spin: Boolean,
	) : BettsPiece {
		override val pictures get() = listOfNotNull(src)
	}

	data class Flight(val at: Float, val seconds: Float, val x: Span, val y: List<Float>, val scale: Float, val tilt: Span)

	data class Fly(val src: String, val frames: Int, val every: Float, val flights: List<Flight>, val hop: Float) : BettsPiece {
		override val pictures get() = listOf(src)
	}

	data class Curtains(val src: String, val closed: Float, val open: Float, val wait: Float, val seconds: Float) : BettsPiece {
		override val pictures get() = listOf(src)
	}

	data class Fireworks(val ground: Float, val colors: List<Color>, val year: Boolean) : BettsPiece

	data class Orbit(
		val colors: List<Color>,
		val count: Int,
		val size: Span,
		val opacity: Span,
		val radius: Span,
		val seconds: Span,
		val at: Pair<Float, Float>,
		val tilt: Float,
		val flat: Float,
		val fadeIn: Float,
	) : BettsPiece

	data class Ball(val x: Float, val y: Float, val to: Float, val size: Float, val colors: List<Color>) : BettsPiece

	data class Countdown(val from: Int, val color: Color) : BettsPiece

	@Suppress("MagicNumber")
	companion object {
		private val WHOLE = Area(0f, 0f, 1920f, 1080f)

		/** Null for a piece this version of the app doesn't know, so older apps can use newer looks. */
		@Suppress("CyclomaticComplexMethod")
		fun read(json: JsonObject): BettsPiece? {
			fun number(name: String, standard: Float) = json[name]?.jsonPrimitive?.float ?: standard
			fun span(name: String, standard: Float) = json[name]?.span() ?: Span(standard, standard)
			fun src() = json.getValue("src").jsonPrimitive.content
			fun colors() = json["colors"]?.jsonArray?.map { it.color() }?.takeIf { it.isNotEmpty() } ?: listOf(Color.White)
			fun stops() = json.getValue("stops").jsonArray.map { stop ->
				val (at, color) = stop.jsonArray
				at.jsonPrimitive.float.coerceIn(0f, 1f) to color.color()
			}.also { require(it.size >= 2) { "A gradient needs two stops" } }
			fun box() = json["box"]?.jsonArray?.map { it.jsonPrimitive.float }?.let { (x, y, w, h) -> Area(x, y, w, h) } ?: WHOLE
			fun wipe() = json["wipe"]?.jsonArray?.let { (wait, seconds) -> Wipe(wait.jsonPrimitive.float, seconds.jsonPrimitive.float.coerceAtLeast(0.1f)) }
			fun at() = json.getValue("at").jsonArray.let { (x, y) -> x.jsonPrimitive.float to y.jsonPrimitive.float }
			fun every(standard: Float) = number("every", standard).coerceAtLeast(0.5f)

			return when (json.text("type")) {
				"gradient" -> Gradient(stops())
				"glow" -> at().let { (x, y) -> Glow(x, y, number("size", 300f).coerceAtLeast(1f), stops(), span("opacity", 1f), every(8f)) }
				"image" -> Picture(src(), box(), span("opacity", 1f), every(8f), number("sway", 0f), number("fadeIn", 0f), wipe(), number("wave", 0f))
				"blink" -> Blink(json.getValue("src").jsonArray.map { it.jsonPrimitive.content }, box(), every(4f))
				"fall" -> Fall(
					count = (json.whole("count") ?: 40).coerceIn(1, 150),
					size = span("size", 6f),
					speed = span("speed", 60f),
					sway = number("sway", 12f),
					opacity = span("opacity", 0.8f),
					color = json["color"]?.color() ?: Color.White,
					src = json.text("src"),
					spin = json["spin"]?.jsonPrimitive?.booleanOrNull ?: false,
				)

				"fly" -> Fly(
					src = src(),
					frames = (json.whole("frames") ?: 1).coerceIn(1, 32),
					every = every(120f),
					flights = json.getValue("flights").jsonArray.map { it.jsonObject }.map { flight ->
						Flight(
							at = flight.getValue("at").jsonPrimitive.float,
							seconds = flight.getValue("seconds").jsonPrimitive.float.coerceAtLeast(0.5f),
							x = flight.getValue("x").span(),
							y = flight.getValue("y").jsonArray.map { it.jsonPrimitive.float }.also { require(it.size == 3) { "A flight needs three heights" } },
							scale = flight["scale"]?.jsonPrimitive?.float ?: 1f,
							tilt = flight["tilt"]?.span() ?: Span(0f, 0f),
						)
					},
					hop = number("hop", 0f),
				)

				"curtains" -> Curtains(src(), number("closed", 980f), number("open", 333f), number("wait", 0.5f), number("seconds", 3.6f).coerceAtLeast(0.1f))
				"fireworks" -> Fireworks(number("ground", 1000f), colors(), json["year"]?.jsonPrimitive?.booleanOrNull ?: false)
				"orbit" -> Orbit(
					colors = colors(),
					count = (json.whole("count") ?: 60).coerceIn(1, 200),
					size = span("size", 16f),
					opacity = span("opacity", 0.8f),
					radius = span("radius", 600f),
					seconds = span("seconds", 30f),
					at = at(),
					tilt = number("tilt", 0f),
					flat = number("flat", 1f),
					fadeIn = number("fadeIn", 0f),
				)

				"ball" -> at().let { (x, y) -> Ball(x, y, number("to", y), number("size", 18f), colors()) }
				"countdown" -> Countdown(json.whole("from") ?: 10, json["color"]?.color() ?: Color.White)
				else -> null
			}
		}
	}
}

// ---------- Reading values ----------

private fun JsonObject?.text(name: String) = (this?.get(name) as? JsonPrimitive)?.contentOrNull
private fun JsonObject?.whole(name: String) = (this?.get(name) as? JsonPrimitive)?.intOrNull

private fun JsonElement.span(): Span = when (this) {
	is JsonArray -> Span(this[0].jsonPrimitive.float, this[1].jsonPrimitive.float)
	else -> jsonPrimitive.float.let { Span(it, it) }
}

private fun JsonElement.color() = requireNotNull(parseColor(jsonPrimitive.content)) { "Color $this" }

private val HEX_COLOR = Regex("""#([0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})""")

/** #rgb, #rrggbb or, for a see-through color, #aarrggbb. */
@Suppress("MagicNumber")
fun parseColor(value: String): Color? {
	if (!HEX_COLOR.matches(value)) return null
	val digits = value.drop(1).let { if (it.length == 3) it.map { digit -> "$digit$digit" }.joinToString("") else it }
	return Color((if (digits.length == 6) "FF$digits" else digits).toLong(16))
}

private val CSS_SETTING = Regex("""--tv-(accent|on-accent|lamp|bg|bg-glow|surface|blank)\s*:\s*(#[0-9a-fA-F]+)\s*[;}]""")
private val CSS_COMMENT = Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL)

/** The theme's color settings in the server's Custom CSS. When one is set twice the last wins, as in a browser. */
@Suppress("MagicNumber")
fun cssColors(css: String): Map<String, String> = CSS_SETTING.findAll(css.replace(CSS_COMMENT, ""))
	.associate { it.groupValues[1] to it.groupValues[2] }
	// CSS puts transparency last, so only solid colors mean the same in both places
	.filterValues { it.length == 4 || it.length == 7 }
