package org.jellyfin.androidtv.betts

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.core.graphics.createBitmap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Fireworks over the city, in the 1920x1080 space the scene is drawn in.
 * The number of sparks is capped so small streaming boxes keep up.
 */
@Suppress("MagicNumber")
class BettsFireworks(private val waterline: Float) {
	private class Rocket(
		val startX: Float,
		val targetX: Float,
		val targetY: Float,
		val life: Float,
		val color: Color,
		val willow: Boolean,
		val ring: Boolean,
		val text: String? = null,
	) {
		var progress = 0f
		var x = startX
		var y = 0f
		var lastX = startX
		var lastY = 0f
	}

	private class Spark(
		var x: Float,
		var y: Float,
		var vx: Float,
		var vy: Float,
		val color: Color,
		val life: Float,
		val gravity: Float,
		val tail: Float,
		val holdX: Float = Float.NaN,
		val holdY: Float = Float.NaN,
	) {
		var age = 0f
	}

	private val rockets = mutableListOf<Rocket>()
	private val sparks = mutableListOf<Spark>()
	private var untilNext = 0.4f
	private var untilYear = 0f

	fun step(dt: Float, secondsLeft: Float, year: Int) {
		// Hold fire for the last seconds of the countdown, then let everything go
		val finale = secondsLeft <= 0f && secondsLeft > -30f
		untilNext -= dt
		if (untilNext <= 0f && (secondsLeft > 12f || secondsLeft <= 0f)) {
			launch()
			if (Random.nextFloat() < (if (finale) 0.7f else 0.2f)) launch()
			untilNext = if (finale) between(0.28f, 0.6f) else between(0.9f, 2.3f)
		}

		// Write the year in sparks at midnight, and again now and then
		if (secondsLeft <= 0f) {
			untilYear -= dt
			if (untilYear <= 0f) {
				untilYear = 46f
				val digits = year.toString()
				rockets += rocket(345f, 260f, GOLD, text = digits.take(2))
				rockets += rocket(1575f, 260f, GOLD, text = digits.drop(2))
			}
		}

		val rocketIterator = rockets.listIterator()
		val burst = mutableListOf<Rocket>()
		while (rocketIterator.hasNext()) {
			val rocket = rocketIterator.next()
			rocket.progress += dt / rocket.life
			val eased = 1f - (1f - rocket.progress.coerceAtMost(1f)).pow(2.2f)
			rocket.lastX = rocket.x
			rocket.lastY = rocket.y
			rocket.x = rocket.startX + (rocket.targetX - rocket.startX) * eased
			rocket.y = waterline - 24f + (rocket.targetY - waterline + 24f) * eased
			if (rocket.progress >= 1f) {
				burst += rocket
				rocketIterator.remove()
			}
		}
		burst.forEach(::explode)

		val slow = exp(-1.4f * dt)
		val pull = (dt * 5f).coerceAtMost(1f)
		val iterator = sparks.iterator()
		while (iterator.hasNext()) {
			val spark = iterator.next()
			spark.age += dt
			if (spark.age >= spark.life || spark.y > waterline) {
				iterator.remove()
			} else if (!spark.holdX.isNaN()) {
				spark.x += (spark.holdX - spark.x) * pull
				spark.y += (spark.holdY - spark.y) * pull
			} else {
				spark.vx *= slow
				spark.vy = spark.vy * slow + spark.gravity * dt
				spark.x += spark.vx * dt
				spark.y += spark.vy * dt
			}
		}
	}

	fun draw(scope: DrawScope) = with(scope) {
		rockets.forEach { rocket ->
			drawLine(
				color = ROCKET,
				start = Offset(rocket.x, rocket.y),
				end = Offset(rocket.lastX - (rocket.x - rocket.lastX) * 3f, rocket.lastY - (rocket.y - rocket.lastY) * 3f),
				strokeWidth = 2.6f,
				cap = StrokeCap.Round,
				alpha = (0.75f * (1f - rocket.progress * 0.6f)).coerceIn(0f, 1f),
				blendMode = BlendMode.Plus,
			)
		}

		sparks.forEach { spark ->
			val age = spark.age / spark.life
			val alpha = (if (age < 0.55f) 1f else 1f - (age - 0.55f) / 0.45f).coerceIn(0f, 1f)
			if (!spark.holdX.isNaN()) {
				drawRect(spark.color, Offset(spark.x - 4f, spark.y - 4f), Size(8f, 8f), alpha = alpha, blendMode = BlendMode.Plus)
			} else {
				drawLine(
					color = spark.color,
					start = Offset(spark.x, spark.y),
					end = Offset(spark.x - spark.vx * spark.tail - 0.4f, spark.y - spark.vy * spark.tail),
					strokeWidth = 2.6f,
					cap = StrokeCap.Round,
					alpha = alpha,
					blendMode = BlendMode.Plus,
				)
			}
		}
	}

	private fun launch() {
		// Mostly either side of the sign-in area, now and then above it
		val middle = Random.nextFloat() < 0.14f
		val x = when {
			middle -> between(0.42f, 0.58f)
			Random.nextBoolean() -> between(0.05f, 0.3f)
			else -> between(0.7f, 0.95f)
		} * 1920f
		val y = (if (middle) between(0.05f, 0.1f) else between(0.12f, 0.42f)) * 1080f
		val kind = Random.nextInt(5)
		rockets += rocket(x, y, COLORS.random(), willow = kind >= 3, ring = kind == 2)
	}

	private fun rocket(
		x: Float,
		y: Float,
		color: Color,
		willow: Boolean = false,
		ring: Boolean = false,
		text: String? = null,
	) = Rocket(x + between(-48f, 48f), x, y, between(0.95f, 1.35f), color, willow, ring, text).also {
		it.y = waterline
		it.lastY = waterline
	}

	private fun explode(rocket: Rocket) {
		if (rocket.text != null) return writeText(rocket)
		if (sparks.size > MAX_SPARKS) return

		val size = between(0.8f, 1.2f)
		repeat(SPARKS_PER_SHELL) { index ->
			val angle = index / SPARKS_PER_SHELL.toFloat() * 2f * PI.toFloat() + between(-0.04f, 0.04f)
			val speed = (if (rocket.ring) 283f else 322f * sqrt(Random.nextFloat())) * size * (if (rocket.willow) 0.78f else 1f)
			sparks += Spark(
				x = rocket.targetX,
				y = rocket.targetY,
				vx = cos(angle) * speed,
				vy = sin(angle) * speed,
				color = if (rocket.willow) GOLD else rocket.color,
				life = if (rocket.willow) between(2.2f, 3.4f) else between(1.2f, 2.1f),
				gravity = if (rocket.willow) 74f else 55f,
				tail = if (rocket.willow) 0.24f else 0.13f,
			)
		}
	}

	private fun writeText(rocket: Rocket) {
		val bitmap = createBitmap(160, 100, Bitmap.Config.ARGB_8888)
		val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
			textSize = 104f
			textAlign = Paint.Align.CENTER
			typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
			color = android.graphics.Color.WHITE
		}
		android.graphics.Canvas(bitmap).drawText(rocket.text.orEmpty(), 80f, 86f, paint)

		for (y in 0 until 100 step 6) for (x in 0 until 160 step 6) {
			if (android.graphics.Color.alpha(bitmap.getPixel(x, y)) < 120) continue
			sparks += Spark(
				x = rocket.targetX,
				y = rocket.targetY,
				vx = 0f,
				vy = 0f,
				color = if (Random.nextFloat() < 0.75f) GOLD else Color.White,
				life = between(4.6f, 5.6f),
				gravity = 0f,
				tail = 0f,
				holdX = rocket.targetX + (x - 80f) * 3f,
				holdY = rocket.targetY + (y - 50f) * 3f,
			)
		}
		bitmap.recycle()
	}

	private fun between(from: Float, to: Float) = from + Random.nextFloat() * (to - from)

	private companion object {
		const val SPARKS_PER_SHELL = 44
		const val MAX_SPARKS = 260
		val GOLD = Color(0xFFFFD77A)
		val ROCKET = Color(0xFFFFE2AA)
		val COLORS = listOf(GOLD, Color(0xFFFFF3CF), Color(0xFFFF7AA8), Color(0xFF8FB8FF), Color(0xFFB98CFF), Color(0xFF7FF0D8), Color(0xFFFF9D5C))
	}
}
