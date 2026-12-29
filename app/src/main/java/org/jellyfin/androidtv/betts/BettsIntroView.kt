package org.jellyfin.androidtv.betts

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.LinearGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.annotation.RequiresApi
import androidx.core.graphics.PathParser
import androidx.core.graphics.withSave
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import timber.log.Timber
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Shows the startup animation over an activity. It has a surface and a thread of its own, so it
 * stays smooth while the screen underneath is being built.
 */
@SuppressLint("ViewConstructor")
@RequiresApi(Build.VERSION_CODES.O)
class BettsIntroView(
	private val activity: ComponentActivity,
	private val art: BettsIntroArt,
	private val sound: BettsIntroSound,
	private val onReady: () -> Unit,
) : SurfaceView(activity), SurfaceHolder.Callback, DefaultLifecycleObserver {
	@Volatile
	private var stopped = false

	@Volatile
	private var skipped = false
	private var worker: Thread? = null
	private var done = false
	private var told = false

	init {
		setZOrderOnTop(true)
		holder.setFormat(PixelFormat.TRANSLUCENT)
		holder.addCallback(this)
		isFocusable = false
	}

	fun attach() {
		activity.addContentView(this, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
		activity.lifecycle.addObserver(this)
		// In case the TV never gives it a surface
		Handler(Looper.getMainLooper()).postDelayed({ if (worker == null) finish() }, NO_SURFACE_MS)
	}

	/** Any button ends it early. */
	fun skip() {
		if (skipped) return
		skipped = true
		sound.stop()
	}

	override fun onPause(owner: LifecycleOwner) = finish()

	override fun onDetachedFromWindow() {
		super.onDetachedFromWindow()
		finish()
	}

	override fun surfaceCreated(holder: SurfaceHolder) = Unit

	override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
		if (worker != null || done || width == 0) return
		worker = thread(name = "BettsIntro") {
			try {
				play(holder, width.toFloat(), height.toFloat())
			} catch (@Suppress("TooGenericExceptionCaught") err: RuntimeException) {
				// Whatever goes wrong here, the app itself should still open
				Timber.w(err, "The startup animation stopped")
			} catch (err: OutOfMemoryError) {
				Timber.w(err, "The startup animation needs more memory than there is")
			}
			post { finish() }
		}
	}

	override fun surfaceDestroyed(holder: SurfaceHolder) {
		stopped = true
		worker?.join(JOIN_MS)
	}

	private fun finish() {
		if (done) return
		done = true
		stopped = true
		worker?.join(JOIN_MS)
		activity.lifecycle.removeObserver(this)
		(parent as? ViewGroup)?.removeView(this)
		ready()
		// The last of the sound is still fading out
		if (skipped) sound.release() else Handler(Looper.getMainLooper()).postDelayed(sound::release, SOUND_TAIL_MS)
		BettsIntro.finished()
	}

	/** The first frame is up, so nothing underneath shows any more and building it can't hold this up. */
	private fun ready() {
		if (told) return
		told = true
		onReady()
	}

	private fun show(holder: SurfaceHolder, content: (Canvas) -> Unit): Boolean {
		val canvas = holder.surface.takeIf { it.isValid }?.lockHardwareCanvas() ?: return false
		try {
			content(canvas)
		} finally {
			holder.surface.unlockCanvasAndPost(canvas)
		}
		return true
	}

	private fun play(holder: SurfaceHolder, width: Float, height: Float) {
		show(holder) { it.drawColor(art.background) }
		post(::ready)
		val waiting = SystemClock.uptimeMillis()
		val drawing = BettsIntroDrawing(art, width, height)
		// Everything once out of sight, so the TV has prepared it by the time it's needed
		for (moment in WARM_UP) show(holder) {
			drawing.draw(it, moment, 0f, 0f, null, false)
			it.drawColor(art.background)
		}
		while (!stopped && !sound.isReady && SystemClock.uptimeMillis() - waiting < SOUND_MS) Thread.sleep(8)

		Timber.i("Startup animation begins, sound ready ${sound.isReady} after ${SystemClock.uptimeMillis() - waiting} ms")
		val start = System.nanoTime()
		var leaving = 0L
		var landed = false
		var frames = 0
		var slowest = 0f
		var last = start
		sound.start()
		while (!stopped) {
			val now = System.nanoTime()
			frames++
			slowest = maxOf(slowest, (now - last) / NANOS)
			last = now
			val t = (now - start) / NANOS
			if (leaving == 0L && (skipped || t >= BettsIntroDrawing.LEAVE && BettsIntro.mayLeave())) {
				leaving = now
				if (!skipped) sound.end()
			}
			val left = if (leaving == 0L) 0f else (now - leaving) / NANOS
			val flight = (left / (if (skipped) SKIP_S else FLIGHT_S)).coerceAtMost(1f)
			val fade = if (flight < 1f) 0f else ((left - (if (skipped) SKIP_S else FLIGHT_S)) / LAND_S).coerceAtMost(1f)
			if (flight >= 1f && !landed) {
				landed = true
				BettsIntro.landed()
			}

			// Skipping early leaves the logo half drawn, so then it only fades
			val target = if (skipped && t < BettsIntroDrawing.COMPLETE) null else BettsIntro.target
			if (!show(holder) { drawing.draw(it, t, flight, fade, target, skipped) } || fade >= 1f) break
		}
		val seconds = (System.nanoTime() - start) / NANOS
		Timber.i("Startup animation: $frames frames in $seconds s, slowest $slowest s, skipped $skipped, sounds ${sound.played}")
	}

	companion object {
		/** Starts the animation over [activity]. [onReady] is the moment to build what is underneath. */
		fun show(activity: ComponentActivity, home: Boolean, waits: Boolean = home, onReady: () -> Unit): BettsIntroView? {
			val (art, sound) = BettsIntro.prepare(activity) ?: return null
			BettsIntro.begin(home, waits)
			return BettsIntroView(activity, art, sound, onReady).also { it.attach() }
		}

		private const val NO_SURFACE_MS = 3_000L
		private const val SOUND_MS = 2_000L
		private const val JOIN_MS = 300L
		private const val SOUND_TAIL_MS = 1_500L
		private const val NANOS = 1e9f
		private const val FLIGHT_S = 0.78f
		private const val SKIP_S = 0.25f
		private const val LAND_S = 0.18f
		private val WARM_UP = listOf(1.5f, 2.0f, 2.8f)
	}
}

/** Draws one moment of the animation. Everything is in the logo's own units. */
@Suppress("MagicNumber")
@RequiresApi(Build.VERSION_CODES.O)
class BettsIntroDrawing(private val art: BettsIntroArt, private val width: Float, private val height: Float) {
	private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
	private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
	private val cutFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
	private val cutLine = Paint(line).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT); strokeWidth = GAP }
	private val shine = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) }

	private val outline = path(art.b)
	private val counter = path(art.counter.path)
	private val play = path(art.play.path)
	private val letters = path(art.letters).apply { fillType = Path.FillType.EVEN_ODD }

	/** The B with its counter already cut out. */
	private val b = Path(outline).apply {
		val hole = Path(counter)
		val edge = Path()
		Paint(line).apply { strokeWidth = art.counter.edge }.getFillPath(counter, edge)
		hole.op(edge, Path.Op.UNION)
		op(hole, Path.Op.DIFFERENCE)
	}
	private val effects = art.extras?.let(::BettsIntroEffects)
	private val beats = art.extras?.beats.orEmpty()
	private val ring = art.extras?.ring?.takeIf { it.size > 1 }?.let { LinearGradient(-30f, 250f, 310f, 80f, it.toIntArray(), null, Shader.TileMode.CLAMP) }

	/** The color of the logo's details: the holiday's own, and the usual one by the time it lands. */
	private var accent = art.accent

	private val outer = PathMeasure(outline, false)
	private val inner = PathMeasure(counter, false)
	private val piece = Path()
	private val front = Path()
	private val back = Path()

	private val picture = Paint(Paint.FILTER_BITMAP_FLAG)
	private val plain = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }
	private val screen = RectF(0f, 0f, width, height)
	private val haloBox = RectF(BX - 330f, BY - 330f, BX + 330f, BY + 330f)

	/** Soft light is drawn once, small, and stretched: much less work than a new gradient for each frame. */
	private fun soft(w: Int, h: Int, shader: Shader) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
		Canvas(it).drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint(Paint.DITHER_FLAG).apply { this.shader = shader })
	}

	/** The outline with a little room around it. */
	private val grown = Path(outline).apply {
		val edge = Path()
		cutLine.getFillPath(outline, edge)
		op(edge, Path.Op.UNION)
	}

	/** Once the ring is all there, the pieces around it don't change any more. */
	private val wholeB: Path
	private val wholeE: Path
	private val wholeBack: Path

	init {
		fun without(from: Path, shape: Path) = Path(from).apply {
			val room = Path(shape)
			val edge = Path()
			cutLine.getFillPath(shape, edge)
			room.op(edge, Path.Op.UNION)
			op(room, Path.Op.DIFFERENCE)
		}
		arc(front, 84f, 205f, .62f, 1f)
		arc(back, -75f, 26f, .5f, 1f)
		wholeB = without(b, front)
		wholeE = without(Path().apply { addPath(letters, art.lettersAt, 0f) }.apply { fillType = Path.FillType.EVEN_ODD }, back)
		wholeBack = Path(back).apply { op(grown, Path.Op.DIFFERENCE) }
	}

	private val halo = soft(256, 256, RadialGradient(128f, 128f, 128f, intArrayOf(alpha(art.glow, .95f), alpha(art.accent, .38f), alpha(art.accent, 0f)), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP))
	private val head = RadialGradient(0f, 0f, 62f, intArrayOf(alpha(art.accent, 1f), alpha(art.accent, .55f), alpha(art.accent, 0f)), floatArrayOf(0f, .38f, 1f), Shader.TileMode.CLAMP)
	private val glint = LinearGradient(0f, 0f, 170f, 50f, intArrayOf(alpha(art.glow, 0f), alpha(art.glow, .85f), alpha(art.glow, 0f)), null, Shader.TileMode.CLAMP)
	private val warmth = soft(480, 270, RadialGradient(
		0f, 0f, 1f, intArrayOf(art.warmth, BettsIntro.mix(art.background, art.warmth, .22f), art.background), floatArrayOf(0f, .6f, 1f), Shader.TileMode.CLAMP,
	).apply { setLocalMatrix(Matrix().apply { setScale(480 * .62f, 270 * .70f); postTranslate(240f, 135f) }) })

	private class Spark(val angle: Float, val speed: Float, val size: Float, val at: Float, val drop: Float)

	private val sparks = Random(7).let { random ->
		fun between(a: Float, b: Float) = a + (b - a) * random.nextFloat()
		List(30) { Spark(between(-75f, 20f), between(60f, 230f), between(1.2f, 3.4f), between(1.70f, 1.88f), between(-50f, 50f)) }
	}

	/**
	 * @param t seconds since the start
	 * @param flight how far the logo is on its way to [target], or out of sight when there is none
	 * @param fade how far it has gone after landing
	 */
	fun draw(canvas: Canvas, t: Float, flight: Float, fade: Float, target: RectF?, quick: Boolean) {
		val away = ease(flight)

		// What hides the screen underneath
		val cover = 1f - if (quick) away else ease(((flight * .78f - .08f) / .70f).coerceIn(0f, 1f))
		val warm = part(t, .18f, .8f)
		if (cover >= 1f && warm >= 1f) {
			// Nothing to see through, so the whole screen is filled only once
			canvas.drawBitmap(warmth, null, screen, plain)
		} else {
			canvas.drawColor(alpha(art.background, cover), PorterDuff.Mode.SRC)
			if (cover * warm > 0f) {
				picture.alpha = (255 * cover * warm).toInt()
				canvas.drawBitmap(warmth, null, screen, picture)
			}
		}

		if (effects != null) canvas.withSave {
			scale(width / 1920f, height / 1080f)
			effects.draw(this, t, cover)
		}

		accent = if (art.accent == art.logoAccent || target == null) art.accent else BettsIntro.mix(art.accent, art.logoAccent, away)
		val visible = (if (target == null) 1f - away else 1f) * (1f - fade)
		if (visible <= 0f) return

		// Close on the B, back for the name, then up to its place on the home screen
		val unit = width / 1920f
		val wide = ease(part(t, 1.72f, 2.45f))
		var zoom = unit * mix(1.95f * (1f + .05f * part(t, .2f, 1.75f)), .80f * (1f + .02f * part(t, 2.45f, 3.2f)), wide)
		var x = width / 2
		var y = height / 2
		if (target != null) {
			val small = target.height() / LOGO_HEIGHT
			zoom = exp(mix(ln(zoom), ln(small), away))
			x = mix(x, target.left + (MIDDLE - LOGO_LEFT) * small, away)
			y = mix(y, target.centerY(), away)
		}

		val faded = visible < 1f
		if (faded) canvas.saveLayerAlpha(null, (255 * visible).toInt())
		canvas.withSave {
			translate(x, y)
			scale(zoom, zoom)
			translate(-mix(BX, MIDDLE, wide), -BY)
			logo(this, t, away)
		}
		if (faded) canvas.restore()
	}

	private fun logo(canvas: Canvas, t: Float, away: Float) {
		val hit = if (t < 1.78f) 0f else exp(-(t - 1.78f) * 4.2f)
		// It flickers on like a projector lamp
		val lamp = when {
			t < .18f -> 0f
			t < .24f -> .55f
			t < .29f -> .2f
			else -> 1f
		}

		val beat = beats.maxOfOrNull { if (t < it) 0f else exp(-(t - it) * 7f) }?.times(1f - part(t, 1.6f, 1.8f)) ?: 0f

		val haloStrength = (.35f * beat + lamp * (.30f + .25f * exp(-(t - .29f).coerceAtLeast(0f) * 5f)) + .55f * hit) * (1f - away)
		if (haloStrength > .004f) canvas.withSave {
			val size = (1f + .79f * hit) * (1f + .22f * beat)
			scale(size, size, BX, BY)
			picture.alpha = (255 * haloStrength.coerceAtMost(1f)).toInt()
			drawBitmap(halo, null, haloBox, picture)
		}

		// The ring goes around the B once, and is behind it for half of the way
		val angle = mix(84f, 386f, ease(part(t, 1.12f, 1.86f)))
		arc(front, 84f, 205f, .62f, ((angle - 84f) / 121f).coerceIn(0f, 1f))
		arc(back, -75f, 26f, .5f, ((angle - 285f) / 101f).coerceIn(0f, 1f))
		val shimmer = ((if (t > 1.12f) .5f else 0f) * (1f - part(t, 1.9f, 2.6f)) + hit * .6f).coerceIn(0f, 1f) * (1f - away)

		// The rest of the name, coming out from behind the B
		val pass = part(t, 2.5f, 3.15f)
		if (t > 2.72f && (pass <= 0f || pass >= 1f)) {
			fill.color = art.lettersColor
			canvas.drawPath(wholeE, fill)
			fill.color = accent
			canvas.drawCircle(art.dot[0] + art.lettersAt, art.dot[1], art.dot[2], fill)
		} else if (t > 1.80f) {
			val slide = art.lettersAt - (1f - part(t, 1.80f, 2.52f)).pow(4) * 1090f
			canvas.saveLayer(238f, 20f, 2400f, 300f, null)
			canvas.clipRect(238f, 20f, 2400f, 300f)
			canvas.withSave {
				translate(slide, 0f)
				fill.color = art.lettersColor
				drawPath(letters, fill)
				val pop = part(t, 2.44f, 2.72f)
				if (pop > 0f) {
					fill.color = accent
					drawCircle(art.dot[0], art.dot[1], art.dot[2] * overshoot(pop), fill)
				}
			}
			if (pass > 0f && pass < 1f) canvas.withSave {
				translate(mix(60f, 1400f, ease(pass)), 0f)
				shine.shader = glint
				drawRect(0f, 0f, 170f, 330f, shine)
			}
			cut(canvas, back)
			canvas.restore()
		}

		// The B: its outline first, then filled in
		if (t > 1.9f) {
			fill.color = art.lettersColor
			canvas.drawPath(wholeB, fill)
		} else if (t > .58f) {
			val solid = part(t, .98f, 1.3f).let { 1f - (1f - it).pow(3) }
			canvas.saveLayer(20f, 20f, 260f, 300f, null)
			fill.color = alpha(art.lettersColor, solid)
			canvas.drawPath(b, fill)
			val trace = 1f - part(t, 1.2f, 1.4f)
			if (trace > 0f) {
				val drawn = ease(part(t, .58f, 1.2f))
				line.color = alpha(art.lettersColor, trace)
				line.strokeWidth = 5f
				piece.rewind()
				outer.getSegment(0f, outer.length * drawn, piece, true)
				inner.getSegment(0f, inner.length * drawn, piece, true)
				canvas.drawPath(piece, line)
			}
			cut(canvas, front)
			canvas.restore()
		}

		// The play button
		if (lamp > 0f) canvas.withSave {
			val size = mix(.55f, 1f, overshoot(part(t, .18f, .55f)))
			scale(size, size, BX, BY)
			glow(this, play, art.play.edge, (.35f * lamp + hit).coerceAtMost(1f) * (1f - away))
			line.color = alpha(accent, lamp)
			line.strokeWidth = art.play.edge
			fill.color = line.color
			if (lamp == 1f) drawPath(play, line)
			drawPath(play, fill)
		}

		// The half of the ring behind the B
		val behind = angle > 205f
		val sparkle = if (t in 1.12f..1.95f) 1f - part(t, 1.82f, 1.95f) else 0f
		if (!back.isEmpty) {
			if (shimmer > .01f || sparkle > 0f) canvas.withSave {
				clipOutPath(grown)
				glow(this, back, 0f, shimmer)
				if (behind) head(this, angle, sparkle)
			}
			ring(canvas, if (t > 1.9f) wholeBack else Path(back).apply { op(grown, Path.Op.DIFFERENCE) }, away)
		} else if (behind && sparkle > 0f) canvas.withSave {
			clipOutPath(grown)
			head(this, angle, sparkle)
		}

		// And the half in front
		glow(canvas, front, 0f, shimmer)
		ring(canvas, front, away)
		if (!behind) head(canvas, angle, sparkle)

		for (spark in sparks) {
			val age = t - spark.at
			if (age <= 0f || age > .85f) continue
			val far = 1f - exp(-age * 3f)
			val (px, py) = onRing(spark.angle, 0f)
			fill.color = alpha(art.glow, (1f - age / .85f) * .9f)
			canvas.drawCircle(px + far * spark.speed, py + spark.drop * far - 14f * far + 70f * age * age, spark.size, fill)
		}
	}

	private fun ring(canvas: Canvas, shape: Path, away: Float) {
		if (ring != null && away < 1f) {
			fill.color = art.lettersColor
			fill.shader = ring
			canvas.drawPath(shape, fill)
			fill.shader = null
			fill.color = alpha(art.logoAccent, away)
			if (away <= 0f) return
		} else {
			fill.color = accent
		}
		canvas.drawPath(shape, fill)
	}

	/** Takes a shape out of what is on the current layer, with a little room around it. */
	private fun cut(canvas: Canvas, shape: Path) {
		if (shape.isEmpty) return
		canvas.drawPath(shape, cutFill)
		canvas.drawPath(shape, cutLine)
	}

	private fun glow(canvas: Canvas, shape: Path, edge: Float, strength: Float) {
		if (strength <= .01f || shape.isEmpty) return
		for (step in 1..4) {
			line.strokeWidth = edge + step * 9f
			line.color = alpha(art.accent, strength * .13f)
			canvas.drawPath(shape, line)
		}
	}

	private fun head(canvas: Canvas, angle: Float, strength: Float) {
		if (strength <= 0f) return
		val (px, py) = onRing(angle, 0f)
		canvas.withSave {
			translate(px, py)
			fill.shader = head
			fill.alpha = (255 * strength).toInt()
			drawCircle(0f, 0f, 62f, fill)
			fill.shader = null
			fill.color = alpha(art.spark, strength)
			drawCircle(0f, 0f, 10f, fill)
		}
	}

	private fun onRing(degrees: Float, side: Float): Pair<Float, Float> {
		val angle = degrees * PI.toFloat() / 180f
		val px = (178f + side) * cos(angle)
		val py = (46f + side) * sin(angle)
		return Pair(139f + px * TILT_COS - py * TILT_SIN, 172f + px * TILT_SIN + py * TILT_COS)
	}

	/** Part of the ring, thin at both ends. [share] is how much of it is there yet. */
	private fun arc(into: Path, from: Float, to: Float, peak: Float, share: Float) {
		into.rewind()
		if (share <= .002f) return
		for (step in 0..STEPS * 2 + 1) {
			val outside = step <= STEPS
			val u = share * (if (outside) step else STEPS * 2 + 1 - step) / STEPS
			val thick = 14f * sin((if (u < peak) u / peak else (1f - u) / (1f - peak)) * PI.toFloat() / 2f)
			val (px, py) = onRing(from + (to - from) * u, if (outside) thick else -thick)
			if (step == 0) into.moveTo(px, py) else into.lineTo(px, py)
		}
		into.close()
	}

	private fun path(data: String): Path = requireNotNull(PathParser.createPathFromPathData(data)) { "A shape in intro.json can't be read" }

	private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
	private fun mix(from: Float, to: Float, share: Float) = from + (to - from) * share
	private fun ease(x: Float) = if (x < .5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f

	/** Goes a little too far and comes back. */
	private fun overshoot(x: Float): Float {
		val u = 1f - (1f - x).pow(3) - 1f
		return 1f + 2.2f * u * u * u + 1.2f * u * u
	}

	private fun alpha(color: Int, share: Float) = (color and 0xFFFFFF) or ((255 * min(1f, share.coerceAtLeast(0f))).toInt() shl 24)

	companion object {
		/** When the logo is all there, and when it leaves. */
		const val COMPLETE = 2.75f
		const val LEAVE = 3.12f

		// The logo in its own units: the middle of the B, and the box around all of it
		private const val BX = 139f
		private const val BY = 162f
		private const val MIDDLE = 636f
		private const val LOGO_LEFT = -36f
		private const val LOGO_HEIGHT = 255f
		private const val GAP = 12f
		private const val STEPS = 40
		private const val TILT_COS = .87462f
		private const val TILT_SIN = -.48481f
	}
}
