package org.jellyfin.androidtv.betts

import android.content.Context
import android.graphics.Color
import android.graphics.RectF
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import timber.log.Timber
import java.io.File
import java.io.IOException

/** A shape from intro.json. The [edge] is drawn around it to round its corners. */
class BettsIntroShape(val path: String, val edge: Float)

/** What the startup animation is drawn from. It comes with the look: see tv/README.md in betts-tv-theme. */
data class BettsIntroArt(
	val b: String,
	val counter: BettsIntroShape,
	val play: BettsIntroShape,
	val letters: String,
	val lettersAt: Float,
	val dot: List<Float>,
	val lettersColor: Int,
	val accent: Int,
	val glow: Int,
	val spark: Int,
	val background: Int,
	val warmth: Int,
	val startSound: String?,
	val endSound: String?,
	/** The logo's own color, which it has again when it lands. A holiday can change [accent] on the way there. */
	val logoAccent: Int = accent,
	val extras: BettsIntroExtras? = null,
) {
	fun with(extras: BettsIntroExtras) = copy(
		accent = extras.colors["accent"] ?: accent,
		glow = extras.colors["glow"] ?: glow,
		spark = extras.colors["spark"] ?: spark,
		background = extras.colors["background"] ?: background,
		warmth = extras.colors["warmth"] ?: warmth,
		extras = extras,
	)

	companion object {
		/** Null when the file has a mistake in it. The app then opens without the animation. */
		@Suppress("MagicNumber")
		fun read(json: String): BettsIntroArt? = try {
			val file = Json.parseToJsonElement(json).jsonObject
			fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content
			fun shape(name: String) = file.getValue(name).jsonObject.let { BettsIntroShape(it.text("path"), it.getValue("edge").jsonPrimitive.float) }
			val colors = file.getValue("colors").jsonObject
			fun color(name: String) = colors.text(name).let { value ->
				require(Regex("#[0-9a-fA-F]{6}").matches(value)) { "Color $value" }
				value.drop(1).toInt(16) or (0xFF shl 24)
			}
			val sounds = file["sounds"]?.jsonObject
			fun sound(name: String) = sounds?.get(name)?.jsonPrimitive?.content?.also { require(Regex("""[\w-]+\.wav""").matches(it)) { "Sound $it" } }
			BettsIntroArt(
				b = file.text("b"), counter = shape("counter"), play = shape("play"),
				letters = file.text("letters"), lettersAt = file.getValue("lettersAt").jsonPrimitive.float,
				dot = file.getValue("dot").jsonArray.map { it.jsonPrimitive.float }.also { require(it.size == 3) { "The dot needs x, y and size" } },
				lettersColor = color("letters"), accent = color("accent"), glow = color("glow"), spark = color("spark"),
				background = color("background"), warmth = color("warmth"),
				startSound = sound("start"), endSound = sound("end"),
			)
		} catch (_: IllegalArgumentException) {
			null
		} catch (_: NoSuchElementException) {
			null
		}
	}
}

/** Loads and plays the two sounds: one for the animation, one for its way out. */
class BettsIntroSound(context: Context, private val art: BettsIntroArt, read: (String) -> ByteArray?) {
	private val pool = SoundPool.Builder().setMaxStreams(4)
		.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
		.build()
	private val ids = mutableMapOf<String, Int>()
	private val ready = mutableSetOf<Int>()
	private val streams = mutableListOf<Int>()
	private var released = false
	private val files = mutableSetOf<String>()

	init {
		pool.setOnLoadCompleteListener { _, id, status -> synchronized(this) { if (status == 0) ready += id else Timber.w("Sound $id wasn't loaded: $status") } }
		listOfNotNull(art.startSound, art.endSound).forEach { name ->
			try {
				read(name)?.let { data ->
					// Named after what is in it, so it's only written when the sound is a new one
					val file = File(context.cacheDir, "intro-${data.contentHashCode()}-$name")
					if (file.length() != data.size.toLong()) file.writeBytes(data)
					files += file.name
					ids[name] = pool.load(file.path, 1)
				}
			} catch (err: IOException) {
				Timber.w(err, "Unable to prepare $name")
			}
		}
		// Sounds of an earlier holiday
		context.cacheDir.listFiles { _, name -> name.startsWith("intro-") && name !in files }?.forEach { it.delete() }
	}

	/** How many sounds Android really started. */
	val played get() = streams.count { it != 0 }

	/** Whether the first sound can start right away. Also true when there is none. */
	@get:Synchronized
	val isReady get() = ids[art.startSound]?.let { it in ready } ?: true

	fun start() = play(art.startSound)
	fun end() = play(art.endSound)

	@Synchronized
	private fun play(name: String?) {
		val id = ids[name]
		if (released || id == null || id !in ready) return
		val stream = pool.play(id, 1f, 1f, 1, 0, 1f)
		streams += stream
		Timber.i("Startup sound $name: $stream")
	}

	/** Cut short with a button. */
	@Synchronized
	fun stop() {
		if (!released) streams.forEach(pool::stop)
	}

	@Synchronized
	fun release() {
		released = true
		pool.release()
	}
}

/**
 * The startup animation. It plays once, the first time the app is opened after it was closed, on
 * top of whichever screen comes first. That screen loads underneath in the meantime.
 */
object BettsIntro {
	private const val LONGEST_WAIT_MS = 2_500L

	/** Still to be played. Decided once for each time the app starts. */
	private var pending = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

	/** On screen now, so nothing else should ask for attention. */
	var running by mutableStateOf(false)
		private set

	/** The home screen leaves its own logo out until the animated one has landed on it. */
	var logoInFlight by mutableStateOf(false)
		private set

	/** Where the logo of the home screen is, once there is one. */
	@Volatile
	var target: RectF? = null

	@Volatile
	private var homeReady = false

	@Volatile
	private var holdUntil = 0L

	private var prepared: Pair<BettsIntroArt, BettsIntroSound>? = null

	/** Kept between asking and playing, so it is only read once. */
	private var art: BettsIntroArt? = null

	private fun art() = art ?: BettsLooks.introArt().also { art = it }

	fun isPending(enabled: Boolean) = pending && enabled && (prepared != null || art() != null)

	/** Loads the sounds. Android needs a moment for that, so this is the first thing to do. */
	fun prepare(context: Context): Pair<BettsIntroArt, BettsIntroSound>? {
		prepared?.let { return it }
		val art = art() ?: return null
		return Pair(art, BettsIntroSound(context.applicationContext, art, BettsLooks::introFile)).also { prepared = it }
	}

	/** Something else was asked for, such as a search by voice. */
	fun skip() {
		pending = false
		prepared?.second?.release()
		prepared = null
		art = null
	}

	fun begin(home: Boolean, waits: Boolean = home) {
		pending = false
		prepared = null
		art = null
		running = true
		logoInFlight = home
		homeReady = !waits
		target = null
		holdUntil = 0L
	}

	/** The screen underneath has something to show. */
	fun homeIsReady() {
		homeReady = true
	}

	/** Asked when the animation would leave. Gives a slow server a moment, but not forever. */
	fun mayLeave(): Boolean {
		val now = SystemClock.uptimeMillis()
		if (holdUntil == 0L) holdUntil = now + LONGEST_WAIT_MS
		return homeReady || now > holdUntil
	}

	fun landed() {
		logoInFlight = false
	}

	fun finished() {
		logoInFlight = false
		running = false
	}

	internal fun mix(from: Int, to: Int, share: Float): Int = Color.rgb(
		(Color.red(from) + (Color.red(to) - Color.red(from)) * share).toInt(),
		(Color.green(from) + (Color.green(to) - Color.green(from)) * share).toInt(),
		(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * share).toInt(),
	)
}
