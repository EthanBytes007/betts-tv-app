package org.jellyfin.androidtv.betts

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.withTranslation
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import timber.log.Timber
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * What a holiday adds to the startup animation, from intro-extras.json in its folder: its own light,
 * and what flies around. The logo and its movements stay the same. See tv/README.md in betts-tv-theme.
 *
 * @param ring colors along the ring
 * @param beats moments at which the light pulses, along with the sound
 */
class BettsIntroExtras(
	val colors: Map<String, Int>,
	val ring: List<Int>,
	val beats: List<Float>,
	val effects: List<JsonObject>,
	val open: (String) -> ByteArray?,
) {
	companion object {
		private val PICTURE = Regex("""[\w-]+\.(webp|png|jpg)""")

		/** Null when the file has a mistake in it. The everyday animation plays then. */
		@Suppress("MagicNumber")
		fun read(json: String, open: (String) -> ByteArray?): BettsIntroExtras? = try {
			val file = Json.parseToJsonElement(json).jsonObject
			val art = BettsIntroExtras(
				colors = file["colors"]?.jsonObject.orEmpty().mapValues { color(it.value.jsonPrimitive.content) },
				ring = file["ring"]?.jsonArray.orEmpty().map { color(it.jsonPrimitive.content) },
				beats = file["beats"]?.jsonArray.orEmpty().map { it.jsonPrimitive.float },
				effects = file["effects"]?.jsonArray.orEmpty().map { it.jsonObject },
				open = open,
			)
			require(art.ring.size != 1) { "The ring needs two colors or more" }
			art
		} catch (err: IllegalArgumentException) {
			Timber.w(err, "The holiday's startup animation has a mistake in it")
			null
		}

		@Suppress("MagicNumber")
		internal fun color(value: String): Int {
			require(Regex("#[0-9a-fA-F]{6}").matches(value)) { "Color $value" }
			return value.drop(1).toInt(16) or (0xFF shl 24)
		}

		internal fun isPicture(name: String) = PICTURE.matches(name)
	}
}

/** Draws a holiday's effects, on a screen of 1920 by 1080. The preview in betts-tv-theme does the same sums. */
@Suppress("MagicNumber", "TooManyFunctions")
internal class BettsIntroEffects(private val extras: BettsIntroExtras) {
	private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
	private val from = Rect()
	private val to = RectF()
	private val pictures = mutableMapOf<String, Bitmap>()
	private var dim = 1f

	private val pieces: List<(Canvas, Float) -> Unit> = extras.effects.mapIndexedNotNull { index, effect ->
		val dice = Dice(1009L * (index + 1))
		try {
			when (effect.getValue("type").jsonPrimitive.content) {
				"image" -> image(effect)
				"run" -> run(effect)
				"drift" -> drift(effect, dice)
				"burst" -> burst(effect, dice)
				"flock" -> flock(effect, dice)
				"fireworks" -> fireworks(effect, dice)
				"orbit" -> orbit(effect, dice)
				// From a newer look than this app
				else -> null
			}
		} catch (err: IllegalArgumentException) {
			Timber.w(err, "Part of the holiday's startup animation has a mistake in it")
			null
		} catch (err: NoSuchElementException) {
			Timber.w(err, "Part of the holiday's startup animation is missing something")
			null
		}
	}

	fun draw(canvas: Canvas, t: Float, share: Float) {
		if (share <= 0f) return
		dim = share
		pieces.forEach { it(canvas, t) }
	}

	/** The same random numbers every time, here and in the preview. */
	private class Dice(private var value: Long) {
		operator fun invoke(from: Float, to: Float): Float {
			value = value * 16807 % 2147483647
			return from + (to - from) * (value / 2147483647.0).toFloat()
		}
	}

	private class Item(val look: Any, val size: Float, val a: Float, val b: Float, val c: Float, val d: Float, val e: Float, val f: Float)

	private fun JsonObject.number(name: String, standard: Float? = null) = this[name]?.jsonPrimitive?.float ?: requireNotNull(standard) { "$name is missing" }
	private fun JsonObject.pair(name: String) = getValue(name).jsonArray.map { it.jsonPrimitive.float }.also { require(it.size == 2) { "$name needs two numbers" } }
	private fun JsonObject.amount() = getValue("count").jsonPrimitive.int.coerceIn(0, 200)

	private fun picture(name: String): Bitmap = pictures.getOrPut(name) {
		require(BettsIntroExtras.isPicture(name)) { "Picture $name" }
		val data = requireNotNull(extras.open(name)) { "$name is missing" }
		requireNotNull(BitmapFactory.decodeByteArray(data, 0, data.size)) { "$name can't be read" }
	}

	/** Pictures, or colors for dots. */
	private fun looks(source: JsonElement?): List<Any> = (source as? JsonArray ?: JsonArray(listOfNotNull(source)))
		.map { it.jsonPrimitive.content }
		.map { if (it.startsWith("#")) BettsIntroExtras.color(it) else picture(it) }
		.also { require(it.isNotEmpty()) { "An effect needs a src" } }

	private fun opacity(share: Float) = (255 * (share * dim).coerceIn(0f, 1f)).toInt()

	private fun item(canvas: Canvas, look: Any, x: Float, y: Float, size: Float, turn: Float, share: Float) {
		if (share <= .004f || y < -size || y > HEIGHT + size || x < -size || x > WIDTH + size) return
		if (look is Bitmap) {
			paint.color = Color.WHITE
			paint.alpha = opacity(share)
			val k = size / max(look.width, look.height) / 2
			canvas.withTranslation(x, y) {
				rotate(turn * DEGREES)
				to.set(-look.width * k, -look.height * k, look.width * k, look.height * k)
				drawBitmap(look, null, to, paint)
			}
		} else {
			paint.color = look as Int
			paint.alpha = opacity(share)
			canvas.drawCircle(x, y, size / 2, paint)
		}
	}

	/** Scenery that comes up as the logo lands. */
	private fun image(effect: JsonObject): (Canvas, Float) -> Unit {
		val look = picture(effect.getValue("src").jsonPrimitive.content)
		val box = effect["box"]?.jsonArray?.map { it.jsonPrimitive.float } ?: listOf(0f, 0f, WIDTH, HEIGHT)
		require(box.size == 4) { "A box needs four numbers" }
		val start = effect.number("from")
		val seconds = effect.number("seconds")
		val rise = effect.number("rise", 0f)
		val most = effect.number("opacity", 1f)
		val wave = effect.number("wave", 0f).takeIf { it > 0f }?.let { BettsWave(look, it) }
		return { canvas, t ->
			val u = 1f - (1f - part(t, start, start + seconds)).pow(3)
			if (u > 0f) {
				paint.color = Color.WHITE
				paint.alpha = opacity(u * most)
				val top = box[1] + (1f - u) * rise
				to.set(box[0], top, box[0] + box[2], top + box[3])
				if (wave != null) wave.draw(canvas, to.left, to.top, to.width(), to.height(), t, paint)
				else canvas.drawBitmap(look, null, to, paint)
			}
		}
	}

	/** Something that hops along the ground. One picture has all moments of a hop below each other. */
	private fun run(effect: JsonObject): (Canvas, Float) -> Unit {
		val look = picture(effect.getValue("src").jsonPrimitive.content)
		val frames = effect.getValue("frames").jsonPrimitive.int.coerceAtLeast(1)
		val start = effect.number("from")
		val seconds = effect.number("seconds")
		val hop = effect.number("hop").coerceAtLeast(.1f)
		val (first, last) = effect.pair("x")
		val ground = effect.number("y")
		val wide = effect.number("size")
		val high = look.height / frames
		val tall = wide * high / look.width
		return { canvas, t ->
			val age = t - start
			if (age >= 0f && age <= seconds) {
				val x = mix(first, last, bettsHops(age, hop) * hop / seconds)
				val frame = (age / hop % 1f * frames).toInt().coerceIn(0, frames - 1)
				paint.color = Color.WHITE
				paint.alpha = opacity(1f)
				from.set(0, frame * high, look.width, (frame + 1) * high)
				to.set(x - wide / 2, ground - tall * .92f, x + wide / 2, ground + tall * .08f)
				canvas.drawBitmap(look, from, to, paint)
			}
		}
	}

	/** Falls, or rises when the speed is below zero. The larger ones are nearer: faster and clearer. */
	private fun drift(effect: JsonObject, dice: Dice): (Canvas, Float) -> Unit {
		val looks = looks(effect["src"])
		val (small, large) = effect.pair("size")
		val (slow, fast) = effect.pair("speed")
		val (faint, clear) = effect.pair("opacity")
		val sway = effect.number("sway", 0f)
		val spin = effect["spin"]?.jsonPrimitive?.boolean == true
		val start = effect.number("from", 0f)
		val items = List(effect.amount()) { Item(looks[it % looks.size], dice(small, large), dice(0f, WIDTH), dice(0f, 1f), dice(1.6f, 3.2f), dice(0f, 6.28f), dice(-3f, 3f), dice(-1f, 1f)) }
		return { canvas, t ->
			val there = part(t, start, start + .9f)
			for (it in items) {
				val near = if (large > small) (it.size - small) / (large - small) else 1f
				val room = HEIGHT + 2 * it.size
				val y = (it.b * room + mix(slow, fast, near) * (t + start)).mod(room) - it.size
				val x = it.a + sway * sin(t * 6.28f / it.c / 2 + it.d)
				val turn = if (spin) it.e + it.f * t else it.e * .12f + .2f * sin(t * 1.6f + it.d)
				item(canvas, it.look, x, y, it.size, turn, there * mix(faint, clear, near))
			}
		}
	}

	/** Thrown out from behind the logo. */
	private fun burst(effect: JsonObject, dice: Dice): (Canvas, Float) -> Unit {
		val looks = looks(effect["src"])
		val (small, large) = effect.pair("size")
		val (slow, fast) = effect.pair("speed")
		val spin = effect["spin"]?.jsonPrimitive?.boolean == true
		val fall = effect.number("fall", 0f)
		val life = effect.number("life")
		val at = effect.number("at")
		val count = effect.amount()
		val items = List(count) {
			val angle = TURN * (it + dice(0f, 1f)) / count
			val speed = dice(slow, fast)
			Item(looks[it % looks.size], dice(small, large), cos(angle), sin(angle), speed, dice(-3f, 3f), dice(-3f, 3f), 0f)
		}
		return { canvas, t ->
			val age = t - at
			if (age > 0f && age <= life) {
				val gone = 1f - exp(-age * 2.4f)
				val share = part(age, 0f, .08f) * (1f - part(age, life * .45f, life))
				for (it in items) {
					val far = it.c * gone
					val turn = if (spin) it.d + it.e * age else it.d * .15f
					item(canvas, it.look, WIDTH / 2 + it.a * (90 + far), HEIGHT / 2 + it.b * (50 + far * .72f) + fall * age * age, it.size * mix(.4f, 1f, part(age, 0f, .35f)), turn, share)
				}
			}
		}
	}

	/** Bats, from one picture with the wing beats below each other. */
	private fun flock(effect: JsonObject, dice: Dice): (Canvas, Float) -> Unit {
		val look = picture(effect.getValue("src").jsonPrimitive.content)
		val frames = effect.getValue("frames").jsonPrimitive.int.coerceAtLeast(1)
		val (small, large) = effect.pair("size")
		val (slow, fast) = effect.pair("speed")
		val at = effect.number("at")
		val flaps = effect.number("flaps")
		val count = effect.amount()
		val high = look.height / frames
		val items = List(count) {
			val angle = TURN * (it + dice(.1f, .9f)) / count
			val speed = dice(slow, fast)
			Item(look, dice(small, large), cos(angle), sin(angle), speed, dice(0f, 4f), dice(0f, .3f), 0f)
		}
		return { canvas, t ->
			for (it in items) {
				val age = t - at - it.e
				if (age <= 0f) continue
				val far = 60 + it.c * age * (.55f + .45f * age)
				val x = WIDTH / 2 + it.a * far
				val y = HEIGHT / 2 + it.b * far * .62f - 40 * age + 16 * sin(age * 9 + it.d)
				if (x < -large || x > WIDTH + large) continue
				val frame = (age * flaps * frames / 2 + it.d).toInt() % frames
				val wide = it.size * mix(.25f, 1f, part(age, 0f, .8f)) / 2
				val tall = wide * high / look.width
				paint.color = Color.WHITE
				paint.alpha = opacity(part(age, 0f, .12f))
				canvas.withTranslation(x, y) {
					rotate((.35f * it.a * it.b + .12f * sin(age * 5 + it.d)) * DEGREES)
					from.set(0, frame * high, look.width, (frame + 1) * high)
					to.set(-wide, -tall, wide, tall)
					drawBitmap(look, from, to, paint)
				}
			}
		}
	}

	/** Glowing specks around the logo. */
	private fun orbit(effect: JsonObject, dice: Dice): (Canvas, Float) -> Unit {
		fun span(name: String) = effect.pair(name).let { (from, to) -> Span(from, to) }
		val specks = BettsOrbit(
			colors = effect.getValue("colors").jsonArray.map { BettsIntroExtras.color(it.jsonPrimitive.content) }.also { require(it.isNotEmpty()) { "An orbit needs colors" } },
			count = effect.amount(), size = span("size"), opacity = span("opacity"), radius = span("radius"), seconds = span("seconds"),
			at = effect.pair("at").let { (x, y) -> x to y }, tilt = effect.number("tilt", 0f), flat = effect.number("flat", 1f), dice = dice::invoke,
		)
		val start = effect.number("from", 0f)
		return { canvas, t -> specks.draw(canvas, t, dim * part(t, start, start + 1.2f)) }
	}

	private class Shot(val at: Float, val x: Float, val y: Float, val size: Float, val color: Int, val other: Int, val rays: List<FloatArray>, val flash: Bitmap, val tail: Shader)

	private fun fireworks(effect: JsonObject, dice: Dice): (Canvas, Float) -> Unit {
		val colors = effect.getValue("colors").jsonArray.map { BettsIntroExtras.color(it.jsonPrimitive.content) }.also { require(it.isNotEmpty()) { "Fireworks need colors" } }
		val shots = effect.getValue("shots").jsonArray.mapIndexed { n, shot ->
			val (at, x, y, size) = shot.jsonArray.map { it.jsonPrimitive.float }.also { require(it.size == 4) { "A firework needs a time, a place and a size" } }
			val color = colors[n % colors.size]
			val clear = color and 0xFFFFFF
			val flash = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
			Canvas(flash).drawRect(0f, 0f, 128f, 128f, Paint().apply { shader = RadialGradient(64f, 64f, 64f, color, clear, Shader.TileMode.CLAMP) })
			Shot(
				at, x, y, size, color, colors[(n + 1) % colors.size],
				List(RAYS) { ray -> (TURN * (ray + dice(-.3f, .3f)) / RAYS).let { floatArrayOf(cos(it), sin(it), dice(.35f, 1f), dice(0f, 1f)) } },
				flash, LinearGradient(0f, 0f, 0f, 90f, color, clear, Shader.TileMode.CLAMP),
			)
		}
		return { canvas, t -> shots.forEach { firework(canvas, it, t) } }
	}

	private fun firework(canvas: Canvas, shot: Shot, t: Float) {
		val up = part(t, shot.at - .55f, shot.at)
		if (up > 0f && up < 1f) canvas.withTranslation(shot.x, mix(HEIGHT, shot.y, 1f - (1f - up).pow(2))) {
			paint.color = Color.WHITE
			paint.alpha = opacity(.8f * (1f - up * .6f))
			paint.shader = shot.tail
			drawRect(-1.6f, 0f, 1.6f, 90f, paint)
			paint.shader = null
		}

		val age = t - shot.at
		if (age <= 0f || age > 1.9f) return
		if (age < .45f) {
			val size = 330 * shot.size
			paint.color = Color.WHITE
			paint.alpha = opacity(.55f * (1f - age / .45f))
			to.set(shot.x - size, shot.y - size, shot.x + size, shot.y + size)
			canvas.drawBitmap(shot.flash, null, to, paint)
		}

		val before = max(0f, age - .13f)
		val front = 1f - exp(-age * 3.1f)
		val back = 1f - exp(-before * 3.1f)
		val fade = 1f - part(age, .75f, 1.9f)
		paint.strokeCap = Paint.Cap.ROUND
		for ((dx, dy, speed, own) in shot.rays) {
			val far = 250 * shot.size * speed
			val x = shot.x + dx * far * front
			val y = shot.y + dy * far * front + 42 * age * age
			val twinkle = if (age > .8f) (.45f + .55f * sin(age * 34 + own * 40)).coerceAtLeast(0f) else 1f
			if (twinkle * fade <= .01f) continue
			paint.color = if (speed > .72f) shot.color else shot.other
			paint.alpha = opacity(fade * twinkle)
			paint.strokeWidth = 3.4f * shot.size
			canvas.drawLine(shot.x + dx * far * back, shot.y + dy * far * back + 42 * before * before, x, y, paint)
			paint.color = Color.WHITE
			paint.alpha = opacity(fade * twinkle * .8f)
			paint.strokeWidth = 4f * shot.size
			canvas.drawPoint(x, y, paint)
		}
	}

	private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
	private fun mix(from: Float, to: Float, share: Float) = from + (to - from) * share

	private companion object {
		const val WIDTH = 1920f
		const val HEIGHT = 1080f
		const val RAYS = 46
		const val TURN = 6.2832f
		const val DEGREES = 180f / PI.toFloat()
	}
}
