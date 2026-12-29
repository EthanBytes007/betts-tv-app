package org.jellyfin.androidtv.betts

import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.translate
import android.animation.ValueAnimator
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.ui.base.Text
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// Every scene is drawn in this space and scaled to the screen
private const val STAGE_WIDTH = 1920f
private const val STAGE_HEIGHT = 1080f
private val STAGE = Size(STAGE_WIDTH, STAGE_HEIGHT)
private const val TURN = 2f * PI.toFloat()

/** The look on show: the one picked by hand, or else today's. */
@Composable
@ReadOnlyComposable
fun rememberBettsLook(): BettsLook = BettsLooks.now()

@Composable
internal fun rememberNow(): State<LocalDateTime> = produceState(LocalDateTime.now()) {
	while (true) {
		// Wake up just after each second so the countdown never skips one
		@Suppress("MagicNumber")
		delay(1_010L - System.currentTimeMillis() % 1_000L)
		value = LocalDateTime.now()
	}
}

// ---------- Where a look shows up ----------

/** The scene behind the sign-in screens. */
@Composable
fun BettsScene() {
	Crossfade(
		targetState = rememberBettsLook(),
		animationSpec = tween(durationMillis = 600),
		label = "BettsScene",
	) { look -> BettsStage(look, look.signIn, Modifier.background(look.colors.background)) }
}

private val logos = ConcurrentHashMap<String, ImageBitmap>()

@Composable
fun BettsLogo(modifier: Modifier = Modifier, home: Boolean = false) {
	val look = rememberBettsLook()
	val picture = look.homeLogo?.takeIf { home } ?: look.logo
	val key = "${look.version}/${look.folder}$picture"
	val logo by produceState(logos[key], key) {
		value = logos[key] ?: picture?.let { name -> withContext(Dispatchers.IO) { BettsLooks.picture(look, name) } }?.also { logos[key] = it }
	}

	Box(modifier, contentAlignment = Alignment.Center) {
		logo?.let { Image(it, contentDescription = BettsLooks.settings.name, contentScale = ContentScale.Fit) }
	}
}

/** The holiday greeting, or a countdown when the look has one. Empty on ordinary days. */
@Composable
fun BettsGreeting() {
	val look = rememberBettsLook()
	val greeting = look.greeting ?: return
	val now by rememberNow()

	Text(
		text = if (look.countdown) newYearCountdown(now) else greeting,
		color = Color.White,
		fontSize = 16.sp,
		fontWeight = FontWeight.W600,
		modifier = Modifier
			.background(Color(0xA8121422), CircleShape)
			.padding(horizontal = 18.dp, vertical = 8.dp),
	)
}

/** Behind every page without artwork. */
@Suppress("MagicNumber")
@Composable
fun BettsPageBackground() {
	val look = rememberBettsLook()

	Box(Modifier.fillMaxSize().background(look.colors.background)) {
		Canvas(Modifier.fillMaxSize()) {
			// The very first frame can be empty, and a glow without a size crashes
			if (size.width <= 0f) return@Canvas
			val radius = size.width * 0.9f
			val center = Offset(size.width / 2f, 0f)
			// Wide and shallow, as on the web
			scale(1f, size.height * 0.525f / radius, pivot = Offset.Zero) {
				drawCircle(Brush.radialGradient(0f to look.colors.glow, 1f to Color.Transparent, center = center, radius = radius), radius, center)
			}
		}
		BettsStage(look, look.page)
	}
}

/** Along the top of every page. It holds still here, and moves on the home screen. */
@Composable
fun BettsTop() {
	val look = rememberBettsLook()
	BettsStage(look, look.top, running = false)
}

/**
 * Seasonal touches for the home screen. The ones over the banner fade out while someone is
 * browsing, so scrolling stays smooth.
 */
@Composable
fun BettsHomeDecor(bannerShare: () -> Float, running: Boolean) {
	val look = rememberBettsLook()
	BettsStage(look, look.home, running = running, strength = bannerShare)
	BettsStage(look, look.top, running = running)
}

/** Keeps words readable over artwork: darker at the left, the top and the bottom. */
@Suppress("MagicNumber")
@Composable
fun BettsArtworkShade() = Box(
	Modifier
		.fillMaxSize()
		.background(Brush.verticalGradient(0f to Color(0x80000000), 0.2f to Color.Transparent))
		.background(Brush.horizontalGradient(0f to Color(0xBF000000), 0.6f to Color(0x80000000), 1f to Color(0x4D000000)))
		.background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xD9000000)))
)

// ---------- Drawing a list of pieces ----------

/**
 * Draws [pieces] back to front. The time is only read while drawing, so a new frame redraws without
 * recomposing. Nothing moves when animations are turned off on the device.
 */
@Composable
fun BettsStage(
	look: BettsLook,
	pieces: List<BettsPiece>,
	modifier: Modifier = Modifier,
	running: Boolean = true,
	strength: () -> Float = { 1f },
) {
	if (pieces.isEmpty()) return

	val pictures by produceState<Map<String, ImageBitmap>?>(null, look.version, look.id, pieces) {
		value = withContext(Dispatchers.IO) {
			buildMap { pieces.flatMap { it.pictures }.distinct().forEach { name -> BettsLooks.picture(look, name)?.let { put(name, it) } } }
		}
	}
	val painters = remember(pictures, pieces) { pictures?.let { found -> pieces.mapNotNull { painterFor(it, found) } } }

	val moving = remember(pieces) { pieces.any { it.moves } && ValueAnimator.areAnimatorsEnabled() }
	val clock = remember(pieces) { mutableFloatStateOf(if (pieces.any { it.moves } && !moving) STILL_TIME else 0f) }
	LaunchedEffect(painters, moving, running) {
		if (painters == null || !moving || !running) return@LaunchedEffect
		var last = withFrameNanos { it }
		while (true) {
			withFrameNanos { now ->
				@Suppress("MagicNumber")
				val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
				last = now
				painters.forEach { it.step(dt) }
				clock.floatValue += dt
			}
		}
	}

	Box(modifier.fillMaxSize()) {
		if (painters != null) Canvas(Modifier.fillMaxSize()) {
			val share = strength()
			if (size.width <= 0f || share <= 0f) return@Canvas
			val time = clock.floatValue
			scale(size.width / STAGE_WIDTH, size.height / STAGE_HEIGHT, pivot = Offset.Zero) {
				painters.forEach { it.draw(this, time, share, moving && running) }
			}
		}

		pieces.filterIsInstance<BettsPiece.Countdown>().forEach { countdown ->
			val now by rememberNow()
			val left = ceil(secondsToNewYear(now)).toInt()
			if (left in 1..countdown.from) {
				Text(
					text = left.toString(),
					color = countdown.color,
					fontSize = 340.sp,
					fontFamily = FontFamily.Serif,
					modifier = Modifier.align(Alignment.Center),
				)
			}
		}
	}
}

/** Far enough in that curtains are open and things have faded in. */
private const val STILL_TIME = 10f

private abstract class Painter {
	open fun step(dt: Float) = Unit
	abstract fun draw(scope: DrawScope, time: Float, strength: Float, running: Boolean)
}

private fun painterFor(piece: BettsPiece, pictures: Map<String, ImageBitmap>): Painter? = when (piece) {
	is BettsPiece.Gradient -> GradientPainter(piece)
	is BettsPiece.Glow -> GlowPainter(piece)
	is BettsPiece.Picture -> pictures[piece.src]?.let { PicturePainter(piece, it) }
	is BettsPiece.Blink -> BlinkPainter(piece, piece.src.mapNotNull(pictures::get))
	is BettsPiece.Fall -> FallPainter(piece, piece.src?.let(pictures::get))
	is BettsPiece.Fly -> pictures[piece.src]?.let { FlyPainter(piece, it) }
	is BettsPiece.Curtains -> pictures[piece.src]?.let { CurtainsPainter(piece, it) }
	is BettsPiece.Fireworks -> FireworksPainter(piece)
	is BettsPiece.Ball -> BallPainter(piece)
	is BettsPiece.Orbit -> OrbitPainter(piece)
	is BettsPiece.Countdown -> null
}

@Suppress("MagicNumber")
private fun Span.pulse(time: Float, every: Float) = at(0.5f + 0.5f * sin(time / every * TURN))

private fun DrawScope.place(image: ImageBitmap, x: Float, y: Float, width: Float, height: Float, alpha: Float) = drawImage(
	image = image,
	dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
	dstSize = IntSize(width.roundToInt(), height.roundToInt()),
	alpha = alpha.coerceIn(0f, 1f),
)

private class GradientPainter(piece: BettsPiece.Gradient) : Painter() {
	private val brush = Brush.verticalGradient(*piece.stops.toTypedArray(), endY = STAGE_HEIGHT)
	override fun draw(scope: DrawScope, time: Float, strength: Float, running: Boolean) =
		scope.drawRect(brush, size = STAGE, alpha = strength)
}

private class GlowPainter(private val piece: BettsPiece.Glow) : Painter() {
	private val center = Offset(piece.x, piece.y)
	private val brush = Brush.radialGradient(*piece.stops.toTypedArray(), center = center, radius = piece.size)

	// One that ends in a solid color fills the stage with it
	private val fills = piece.stops.last().second.alpha > 0f

	override fun draw(scope: DrawScope, time: Float, strength: Float, running: Boolean) {
		val alpha = piece.opacity.pulse(time, piece.every) * strength
		if (fills) scope.drawRect(brush, size = STAGE, alpha = alpha)
		else scope.drawCircle(brush, radius = piece.size, center = center, alpha = alpha)
	}
}

@Suppress("MagicNumber")
private val WIPE_EASING = CubicBezierEasing(0.3f, 0f, 0.15f, 1f)

private class PicturePainter(private val piece: BettsPiece.Picture, private val image: ImageBitmap) : Painter() {
	private val wave = if (piece.wave > 0f) BettsWave(image.asAndroidBitmap(), piece.wave) else null
	private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)

	override fun draw(scope: DrawScope, time: Float, strength: Float, running: Boolean) {
		val faded = if (piece.fadeIn > 0f) (time / piece.fadeIn).coerceIn(0f, 1f) else 1f
		val x = piece.box.x + piece.sway * sin(time / piece.every * TURN / 2f)
		val shown = piece.wipe?.let { WIPE_EASING.transform(((time - it.wait) / it.seconds).coerceIn(0f, 1f)) } ?: 1f
		if (shown <= 0f) return
		scope.clipRect(left = -STAGE_WIDTH, right = if (shown < 1f) x + piece.box.width * shown else 2f * STAGE_WIDTH, top = -STAGE_HEIGHT, bottom = 2f * STAGE_HEIGHT) {
			val alpha = piece.opacity.pulse(time, piece.every) * faded * strength
			if (wave == null) {
				place(image, x, piece.box.y, piece.box.width, piece.box.height, alpha)
			} else drawIntoCanvas { canvas ->
				paint.alpha = (255 * alpha.coerceIn(0f, 1f)).roundToInt()
				wave.draw(canvas.nativeCanvas, x, piece.box.y, piece.box.width, piece.box.height, time, paint)
			}
		}
	}
}

@Suppress("MagicNumber")
private class BlinkPainter(private val piece: BettsPiece.Blink, private val images: List<ImageBitmap>) : Painter() {
	override fun draw(scope: DrawScope, time: Float, strength: Float, running: Boolean) = images.forEachIndexed { index, image ->
		val wave = cos((time / piece.every - index / images.size.toFloat()) * TURN)
		val alpha = if (running) 0.3f + 0.7f * sqrt(wave.coerceAtLeast(0f)) else 1f
		scope.place(image, piece.box.x, piece.box.y, piece.box.width, piece.box.height, alpha * strength)
	}
}

@Suppress("MagicNumber")
private class FallPainter(private val piece: BettsPiece.Fall, private val image: ImageBitmap?) : Painter() {
	private class Flake(random: Random) {
		val x = random.nextFloat() * STAGE_WIDTH
		val y = random.nextFloat() * STAGE_HEIGHT
		val depth = random.nextFloat()
		val phase = random.nextFloat() * TURN
	}

	// The same every time, so it doesn't jump when a page is opened again, but different for each picture
	private val flakes = Random(24 + (piece.src?.hashCode() ?: 0)).let { random -> List(piece.count) { Flake(random) } }
	private val margin = maxOf(piece.size.from, piece.size.to)

	override fun draw(scope: DrawScope, time: Float, strength: Float, running: Boolean) = flakes.forEach { flake ->
		val size = piece.size.at(flake.depth)
		val y = (flake.y + time * piece.speed.at(flake.depth)).mod(STAGE_HEIGHT + 2f * margin) - margin
		val x = flake.x + sin(time * 0.6f + flake.phase) * piece.sway * (0.4f + 0.6f * flake.depth)
		val alpha = (piece.opacity.at(flake.depth) * strength).coerceIn(0f, 1f)
		if (image == null) {
			scope.drawCircle(piece.color, size / 2f, Offset(x, y), alpha = alpha)
		} else {
			val height = size * image.height / image.width
			val turn = if (piece.spin) (time * 40f * (0.5f + flake.depth) + flake.phase * 57f) % 360f else sin(time + flake.phase) * 12f
			scope.rotate(turn, pivot = Offset(x, y)) { place(image, x - size / 2f, y - height / 2f, size, height, alpha) }
		}
	}
}

@Suppress("MagicNumber")
private class FlyPainter(private val piece: BettsPiece.Fly, private val image: ImageBitmap) : Painter() {
	private val frameHeight = image.height / piece.frames

	override fun draw(scope: DrawScope, time: Float, strength: Float, running: Boolean) {
		val loop = time % piece.every
		val flight = piece.flights.firstOrNull { loop >= it.at && loop < it.at + it.seconds } ?: return
		val age = loop - flight.at
		// Something that hops has one hop in its pictures. Anything else beats its wings.
		val progress = if (piece.hop > 0f) (bettsHops(age, piece.hop) * piece.hop / flight.seconds).coerceAtMost(1f) else age / flight.seconds
		val frame = if (piece.hop > 0f) (age / piece.hop % 1f * piece.frames).toInt() else (time / 0.14f).toInt()
		val centerX = flight.x.at(progress) / 100f * STAGE_WIDTH
		// A smooth curve through the start, middle and end heights
		val (start, middle, end) = flight.y
		val control = 2f * middle - (start + end) / 2f
		val rest = 1f - progress
		val top = (rest * rest * start + 2f * rest * progress * control + progress * progress * end) / 100f * STAGE_HEIGHT
		val center = Offset(centerX, top + frameHeight / 2f)
		// Pictures face right, so one that flies left is turned around
		val direction = if (flight.x.to < flight.x.from) -1f else 1f

		scope.rotate(flight.tilt.at(progress), pivot = center) {
			scale(direction * abs(flight.scale), abs(flight.scale), pivot = center) {
				drawImage(
					image = image,
					srcOffset = IntOffset(0, frame % piece.frames * frameHeight),
					srcSize = IntSize(image.width, frameHeight),
					dstOffset = IntOffset((centerX - image.width / 2f).roundToInt(), top.roundToInt()),
					dstSize = IntSize(image.width, frameHeight),
					alpha = strength,
				)
			}
		}
	}
}

@Suppress("MagicNumber")
private class CurtainsPainter(private val piece: BettsPiece.Curtains, private val image: ImageBitmap) : Painter() {
	private val easing = CubicBezierEasing(0.55f, 0.05f, 0.2f, 1f)

	override fun draw(scope: DrawScope, time: Float, strength: Float, running: Boolean) {
		// Two halves that gather towards the sides
		val open = easing.transform(((time - piece.wait) / piece.seconds).coerceIn(0f, 1f))
		val width = piece.closed + (piece.open - piece.closed) * open
		scope.place(image, 0f, 0f, width, STAGE_HEIGHT, strength)
		scope.scale(-1f, 1f, pivot = Offset(STAGE_WIDTH / 2f, 0f)) { place(image, 0f, 0f, width, STAGE_HEIGHT, strength) }
	}
}

private class FireworksPainter(private val piece: BettsPiece.Fireworks) : Painter() {
	private val fireworks = BettsFireworks(piece.ground, piece.colors)

	override fun step(dt: Float) {
		val now = LocalDateTime.now()
		if (piece.year) fireworks.step(dt, secondsToNewYear(now), newYearFor(now)) else fireworks.step(dt, Float.MAX_VALUE, now.year)
	}

	override fun draw(scope: DrawScope, time: Float, strength: Float, running: Boolean) = fireworks.draw(scope)
}

private class OrbitPainter(private val piece: BettsPiece.Orbit) : Painter() {
	private val random = Random(ORBIT_SEED)
	private val specks = BettsOrbit(
		colors = piece.colors.map { it.toArgb() }, count = piece.count, size = piece.size, opacity = piece.opacity, radius = piece.radius,
		seconds = piece.seconds, at = piece.at, tilt = piece.tilt, flat = piece.flat, dice = { from, to -> from + (to - from) * random.nextFloat() },
	)

	override fun draw(scope: DrawScope, time: Float, strength: Float, running: Boolean) = scope.drawIntoCanvas { canvas ->
		val faded = if (piece.fadeIn > 0f) (time / piece.fadeIn).coerceIn(0f, 1f) else 1f
		specks.draw(canvas.nativeCanvas, time, strength * faded)
	}

	private companion object {
		const val ORBIT_SEED = 24
	}
}

@Suppress("MagicNumber")
private class BallPainter(private val piece: BettsPiece.Ball) : Painter() {
	private val halo = piece.size * 3.6f
	private val glow = Brush.radialGradient(0f to Color(0xFFFFF0C8), 1f to Color(0x00FFD77A), center = Offset.Zero, radius = halo)

	override fun draw(scope: DrawScope, time: Float, strength: Float, running: Boolean) {
		// Starts down the pole a minute before midnight
		val fall = (1f - secondsToNewYear(LocalDateTime.now()) / 60f).coerceIn(0f, 1f)
		val center = Offset(piece.x, piece.y + (piece.to - piece.y) * fall)
		scope.translate(center.x, center.y) { drawCircle(glow, radius = halo, center = Offset.Zero, alpha = 0.55f + 0.14f * sin(time * 2.2f)) }
		scope.drawCircle(Color(0xFFF3D999), radius = piece.size, center = center)

		// Turning facets
		for (index in 0 until 60) {
			val ring = index / 10
			val latitude = (ring - 2.5f) / 3.2f
			val longitude = (index % 10) / 10f * TURN + time * 0.5f + ring * 0.3f
			if (cos(longitude) < 0f) continue
			scope.drawCircle(
				color = piece.colors[index % piece.colors.size],
				radius = piece.size * 0.145f,
				center = center + Offset(sin(longitude) * sqrt(1f - latitude * latitude), latitude) * (piece.size * 0.89f),
				alpha = 0.65f + 0.3f * sin(longitude * 3f + index * 1.7f + time * 3f),
			)
		}
	}
}
