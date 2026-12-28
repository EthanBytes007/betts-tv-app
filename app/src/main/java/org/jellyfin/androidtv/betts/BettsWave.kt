package org.jellyfin.androidtv.betts

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** A picture that waves like a flag. It is held at the left side, and moves [height] up and down at the other. */
@Suppress("MagicNumber")
internal class BettsWave(private val picture: Bitmap, private val height: Float) {
	private val points = FloatArray((ACROSS + 1) * 2 * 2)
	private val shade = IntArray((ACROSS + 1) * 2)

	fun draw(canvas: Canvas, x: Float, y: Float, wide: Float, high: Float, time: Float, paint: Paint) {
		val moment = time * 2f * PI.toFloat() / SECONDS
		for (i in 0..ACROSS) {
			val u = i / ACROSS.toFloat()
			val px = x + u * wide - height * .2f * u * sin(u * 6f - moment)
			val py = y + height * (u.pow(.8f) * sin(u * 7f - moment) + .4f * u * u)
			// Darker where it turns away from the light
			val light = (255 * (1f - .24f * sqrt(u) * (.5f + .5f * cos(u * 7f - moment)))).toInt()
			for (row in 0..1) {
				val at = row * (ACROSS + 1) + i
				points[at * 2] = px
				points[at * 2 + 1] = py + row * high
				shade[at] = Color.rgb(light, light, light)
			}
		}
		canvas.drawBitmapMesh(picture, ACROSS, 1, points, 0, shade, 0, paint)
	}

	private companion object {
		const val ACROSS = 40
		const val SECONDS = 2.6f
	}
}

/** How many hops something has moved after [time]. It only moves while it is off the ground. */
@Suppress("MagicNumber")
internal fun bettsHops(time: Float, hop: Float): Float {
	val hops = time / hop
	val done = hops.toInt()
	return done + ((hops - done - .2f) / .62f).coerceIn(0f, 1f)
}
