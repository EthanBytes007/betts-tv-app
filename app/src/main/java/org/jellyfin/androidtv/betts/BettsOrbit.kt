package org.jellyfin.androidtv.betts

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Glowing specks that float around the middle, in the same tilted plane as the logo's ring, on a screen
 * of 1920 by 1080. The startup animation and the scenes both use it. The preview in betts-tv-theme does
 * the same sums.
 *
 * @param size across the light of a speck, from the far ones to the near ones
 * @param radius of their paths
 * @param seconds to go around once, for the inner and the outer paths
 * @param dice a random number between two others
 */
@Suppress("MagicNumber")
class BettsOrbit(
	colors: List<Int>,
	count: Int,
	private val size: Span,
	private val opacity: Span,
	private val radius: Span,
	private val seconds: Span,
	private val at: Pair<Float, Float>,
	tilt: Float,
	private val flat: Float,
	dice: (Float, Float) -> Float,
) {
	private class Speck(val glow: Bitmap, val far: Float, val angle: Float, val lift: Float, val size: Float, val pace: Float, val phase: Float)

	private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
	private val box = RectF()
	private val tiltCos = cos(tilt * PI.toFloat() / 180f)
	private val tiltSin = sin(tilt * PI.toFloat() / 180f)

	/** Drawn once and stretched, which is much less work than new light for every speck. */
	private val glows = colors.map { color ->
		createBitmap(GLOW, GLOW).also {
			val middle = GLOW / 2f
			val light = BettsIntro.mix(color, Color.WHITE, .45f)
			val shades = intArrayOf(light, light, see(color, .6f), see(color, .18f), see(color, 0f))
			Canvas(it).drawRect(0f, 0f, GLOW.toFloat(), GLOW.toFloat(), Paint().apply {
				shader = RadialGradient(middle, middle, middle, shades, floatArrayOf(0f, .1f, .22f, .5f, 1f), Shader.TileMode.CLAMP)
			})
		}
	}

	private val specks = List(count.coerceIn(0, 200)) {
		Speck(glows[it % glows.size], dice(0f, 1f), dice(0f, TURN), dice(-1f, 1f), dice(0f, 1f), dice(1.4f, 3.6f), dice(0f, TURN))
	}

	fun draw(canvas: Canvas, t: Float, share: Float) {
		if (share <= 0f) return
		for (it in specks) {
			val angle = it.angle + t * TURN / max(1f, seconds.at(it.far))
			// In front of the logo they are nearer: larger and brighter
			val near = .5f + .5f * sin(angle)
			val far = radius.at(it.far)
			// The slow wave that they float on
			val lift = 46f * sin(angle * 2f - t * .7f) + it.lift * 60f + 14f * sin(t * .9f + it.phase)
			val px = far * cos(angle)
			val py = far * flat * sin(angle) + lift
			val x = at.first + px * tiltCos - py * tiltSin
			val y = at.second + px * tiltSin + py * tiltCos
			val half = size.at(it.size * it.size * (.35f + .65f * near)) / 2f
			if (x < -half || x > 1920f + half || y < -half || y > 1080f + half) continue
			val twinkle = .5f + .5f * sin(t * TURN / it.pace + it.phase)
			paint.alpha = (255 * (opacity.at(near) * (.35f + .65f * twinkle * twinkle) * share).coerceIn(0f, 1f)).toInt()
			box.set(x - half, y - half, x + half, y + half)
			canvas.drawBitmap(it.glow, null, box, paint)
		}
	}

	private fun see(color: Int, share: Float) = (color and 0xFFFFFF) or ((255 * share).toInt() shl 24)

	private companion object {
		const val GLOW = 64
		const val TURN = 6.2832f
	}
}
