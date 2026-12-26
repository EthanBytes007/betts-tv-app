package org.jellyfin.androidtv.betts

import android.animation.ValueAnimator
import androidx.annotation.DrawableRes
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
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.base.Text
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.PI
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

/** The season on show: the one being previewed, or else today's. */
@Composable
fun rememberBettsSeason(): BettsSeason {
	val preview by BettsSeason.preview.collectAsState()
	val today by produceState(BettsSeason.on(LocalDate.now())) {
		while (true) {
			delay(1_000)
			value = BettsSeason.on(LocalDate.now())
		}
	}
	return preview ?: today
}

/** The animated scene behind the sign-in screens. */
@Composable
fun BettsScene() {
	Crossfade(
		targetState = rememberBettsSeason(),
		animationSpec = tween(durationMillis = 600),
		label = "BettsScene",
	) { season ->
		when (season) {
			BettsSeason.NEW_YEAR -> NewYearScene()
			BettsSeason.CHRISTMAS -> ChristmasScene()
			BettsSeason.THEATRE -> TheatreScene()
		}
	}
}

@Composable
fun BettsLogo(modifier: Modifier = Modifier) {
	Image(
		painter = painterResource(rememberBettsSeason().logo),
		contentDescription = stringResource(R.string.app_name),
		contentScale = ContentScale.Fit,
		modifier = modifier,
	)
}

/** The holiday greeting, with a live countdown at New Year. Empty the rest of the year. */
@Composable
fun BettsGreeting() {
	val season = rememberBettsSeason()
	val greeting = season.greeting ?: return
	val now by rememberNow()

	Text(
		text = if (season == BettsSeason.NEW_YEAR) newYearCountdown(now) else greeting,
		color = Color.White,
		fontSize = 16.sp,
		fontWeight = FontWeight.W600,
		modifier = Modifier
			.background(Color(0xA8121422), CircleShape)
			.padding(horizontal = 18.dp, vertical = 8.dp),
	)
}

@Composable
internal fun rememberNow(): State<LocalDateTime> = produceState(LocalDateTime.now()) {
	while (true) {
		// Wake up just after each second so the countdown never skips one
		@Suppress("MagicNumber")
		delay(1_010L - System.currentTimeMillis() % 1_000L)
		value = LocalDateTime.now()
	}
}

/**
 * Seconds since the scene appeared. Read it only while drawing, so a new frame redraws without
 * recomposing. When animations are turned off on the device it stays at [still].
 */
@Composable
private fun rememberSceneClock(still: Float, running: Boolean = true, onFrame: (dt: Float) -> Unit = {}): FloatState {
	val moving = remember { ValueAnimator.areAnimatorsEnabled() }
	val clock = remember { mutableFloatStateOf(if (moving) 0f else still) }
	LaunchedEffect(moving, running) {
		if (!moving || !running) return@LaunchedEffect
		var last = withFrameNanos { it }
		while (true) {
			withFrameNanos { now ->
				@Suppress("MagicNumber")
				val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
				last = now
				onFrame(dt)
				clock.floatValue += dt
			}
		}
	}
	return clock
}

@Composable
private fun art(@DrawableRes id: Int): ImageBitmap = ImageBitmap.imageResource(id)

@Composable
private fun Stage(draw: DrawScope.() -> Unit) = Canvas(Modifier.fillMaxSize()) {
	scale(size.width / STAGE_WIDTH, size.height / STAGE_HEIGHT, pivot = Offset.Zero) { draw() }
}

private fun DrawScope.place(
	image: ImageBitmap,
	x: Float = 0f,
	y: Float = 0f,
	width: Float = STAGE_WIDTH,
	height: Float = STAGE_HEIGHT,
	alpha: Float = 1f,
) = drawImage(
	image = image,
	dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
	dstSize = IntSize(width.roundToInt(), height.roundToInt()),
	alpha = alpha.coerceIn(0f, 1f),
)

// ---------- Every day: the picture house ----------

private val curtainEasing = CubicBezierEasing(0.55f, 0.05f, 0.2f, 1f)

@Suppress("MagicNumber")
@Composable
private fun TheatreScene() {
	val clock = rememberSceneClock(still = 10f)
	val curtain = art(R.drawable.betts_theatre_curtain)
	val projector = art(R.drawable.betts_theatre_projector)
	val front = art(R.drawable.betts_theatre_front)
	val screen = remember {
		Brush.radialGradient(
			0f to Color(0xFF57463E),
			0.42f to Color(0xFF3A2B28),
			0.78f to Color(0xFF1C1113),
			1f to Color(0xFF0D0608),
			center = Offset(960f, 475f),
			radius = 1190f,
		)
	}

	Stage {
		val time = clock.floatValue
		drawRect(screen, size = STAGE)

		// Two halves that gather towards the sides
		val open = curtainEasing.transform(((time - 0.5f) / 3.6f).coerceIn(0f, 1f))
		val width = 980f - 647f * open
		place(curtain, width = width)
		scale(-1f, 1f, pivot = Offset(960f, 0f)) { place(curtain, width = width) }

		// Light from the projection booth
		val flicker = 0.78f + 0.12f * sin(time * 0.9f) + 0.06f * sin(time * 2.7f + 1f)
		place(projector, x = -40f - 7f * (1f + sin(time * 0.28f)), y = -40f, width = 2000f, height = 1160f, alpha = flicker * open)

		place(front)
	}
}

// ---------- Christmas: a snowy night and a passing sleigh ----------

/** One pass of the sleigh, in percent of the screen. [scale] below zero flies to the left. */
private class Flight(
	val start: Float,
	val seconds: Float,
	val x: Pair<Float, Float>,
	val y: Triple<Float, Float, Float>,
	val scale: Float,
	val tilt: Pair<Float, Float>,
)

private const val FLIGHTS_LOOP = 172f
private val flights = listOf(
	Flight(3f, 14f, -44f to 144f, Triple(20f, 12.5f, 11f), 0.8f, -4f to 0f),
	Flight(39f, 18f, 125f to -25f, Triple(9f, 8f, 13f), -0.42f, 2f to 0f),
	Flight(83f, 11f, -54f to 154f, Triple(27f, 14.5f, 8f), 1f, -8f to 0f),
	Flight(119f, 21f, 119f to -19f, Triple(17f, 9.5f, 8f), -0.3f, -1f to 0f),
	Flight(151f, 13f, 139f to -39f, Triple(12f, 14f, 22f), -0.7f, 4f to 0f),
)

@Suppress("MagicNumber")
private class Flake(random: Random) {
	val x = random.nextFloat() * STAGE_WIDTH
	val y = random.nextFloat() * STAGE_HEIGHT
	val depth = random.nextFloat()
	val radius = 1.6f + depth * 4.2f
	val speed = 26f + depth * 62f
	val sway = random.nextFloat() * 2f * PI.toFloat()
}

@Suppress("MagicNumber")
private fun DrawScope.drawSnow(snow: List<Flake>, time: Float, strength: Float = 1f) = snow.forEach { flake ->
	val y = (flake.y + time * flake.speed) % (STAGE_HEIGHT + 20f) - 10f
	val x = flake.x + sin(time * 0.6f + flake.sway) * (8f + flake.depth * 16f)
	drawCircle(Color.White, flake.radius, Offset(x, y), alpha = (0.35f + flake.depth * 0.5f) * strength)
}

/**
 * Seasonal touches for the home screen. Fairy lights stay up all through December. Snow falls while
 * the banner is showing and clears when someone is browsing, so scrolling stays smooth.
 */
@Suppress("MagicNumber")
@Composable
fun BettsHomeDecor(bannerShare: () -> Float, running: Boolean) {
	if (rememberBettsSeason() != BettsSeason.CHRISTMAS) return

	val clock = rememberSceneClock(still = 1f, running = running)
	val wire = art(R.drawable.betts_christmas_wire)
	val lightsA = art(R.drawable.betts_christmas_lights_a)
	val lightsB = art(R.drawable.betts_christmas_lights_b)
	val snow = remember { Random(12).let { random -> List(36) { Flake(random) } } }

	Stage {
		val time = clock.floatValue
		val share = bannerShare()
		if (share > 0f) drawSnow(snow, time, strength = share * 0.7f)
		val blink = cos(time * PI.toFloat() / 2f)
		place(wire, height = 54f)
		place(lightsA, height = 54f, alpha = 0.35f + 0.65f * sqrt(blink.coerceAtLeast(0f)))
		place(lightsB, height = 54f, alpha = 0.35f + 0.65f * sqrt((-blink).coerceAtLeast(0f)))
	}
}

@Suppress("MagicNumber")
@Composable
private fun ChristmasScene() {
	val clock = rememberSceneClock(still = 1f)
	val hill = art(R.drawable.betts_christmas_hill)
	val stars = art(R.drawable.betts_christmas_stars)
	val sleigh = art(R.drawable.betts_christmas_santa)
	val wire = art(R.drawable.betts_christmas_wire)
	val lightsA = art(R.drawable.betts_christmas_lights_a)
	val lightsB = art(R.drawable.betts_christmas_lights_b)
	val snow = remember { Random(24).let { random -> List(80) { Flake(random) } } }
	val sky = remember {
		Brush.verticalGradient(
			0f to Color(0xFF040916),
			0.45f to Color(0xFF0D1D3D),
			0.85f to Color(0xFF35588C),
			endY = STAGE_HEIGHT,
		)
	}
	val window = remember {
		Brush.radialGradient(
			0f to Color(0x4DFFC868),
			0.45f to Color(0x1FFFC868),
			1f to Color.Transparent,
			center = Offset(1483f, 888f),
			radius = 114f,
		)
	}

	Stage {
		val time = clock.floatValue
		drawRect(sky, size = STAGE)
		place(stars, height = 670f, alpha = 0.68f + 0.32f * sin(time * 0.63f))
		place(hill)
		drawCircle(window, radius = 114f, center = Offset(1483f, 888f), alpha = 0.72f + 0.18f * sin(time * 0.7f))

		val loop = time % FLIGHTS_LOOP
		flights.firstOrNull { loop >= it.start && loop < it.start + it.seconds }?.let { flight ->
			drawSleigh(sleigh, flight, (loop - flight.start) / flight.seconds, frame = (time / 0.14f).toInt() % 4)
		}

		drawSnow(snow, time)

		// Fairy lights along the top, two sets taking turns
		val blink = cos(time * PI.toFloat() / 2f)
		place(wire, height = 54f)
		place(lightsA, height = 54f, alpha = 0.25f + 0.75f * sqrt(blink.coerceAtLeast(0f)))
		place(lightsB, height = 54f, alpha = 0.25f + 0.75f * sqrt((-blink).coerceAtLeast(0f)))
	}
}

@Suppress("MagicNumber")
private fun DrawScope.drawSleigh(sleigh: ImageBitmap, flight: Flight, progress: Float, frame: Int) {
	val centerX = (flight.x.first + (flight.x.second - flight.x.first) * progress) / 100f * STAGE_WIDTH
	// A smooth curve through the start, middle and end heights
	val (start, middle, end) = flight.y
	val control = 2f * middle - (start + end) / 2f
	val rest = 1f - progress
	val top = (rest * rest * start + 2f * rest * progress * control + progress * progress * end) / 100f * STAGE_HEIGHT
	val center = Offset(centerX, top + sleigh.height / 8f)
	val tilt = flight.tilt.first + (flight.tilt.second - flight.tilt.first) * progress
	val frameHeight = sleigh.height / 4

	rotate(tilt, pivot = center) {
		scale(flight.scale, kotlin.math.abs(flight.scale), pivot = center) {
			drawImage(
				image = sleigh,
				srcOffset = IntOffset(0, frame * frameHeight),
				srcSize = IntSize(sleigh.width, frameHeight),
				dstOffset = IntOffset((centerX - sleigh.width / 2f).roundToInt(), top.roundToInt()),
				dstSize = IntSize(sleigh.width, frameHeight),
			)
		}
	}
}

// ---------- New Year: the city, a ball drop and fireworks ----------

// Where things are in betts_newyear_city
private const val WATERLINE = 880f
private const val BALL_X = 1564.8f
private const val BALL_TOP = 274f
private const val BALL_LOW = 384f

@Suppress("MagicNumber")
@Composable
internal fun NewYearScene() {
	val fireworks = remember { BettsFireworks(WATERLINE) }
	val clock = rememberSceneClock(still = 1f) { dt ->
		val now = LocalDateTime.now()
		fireworks.step(dt, secondsToNewYear(now), newYearFor(now))
	}
	val city = art(R.drawable.betts_newyear_city)
	val crowd = art(R.drawable.betts_newyear_front)
	val sky = remember {
		Brush.verticalGradient(
			0f to Color(0xFF05040F),
			0.38f to Color(0xFF120D2E),
			0.66f to Color(0xFF3A2149),
			0.82f to Color(0xFF8A4A4C),
			endY = STAGE_HEIGHT,
		)
	}
	val shade = remember { // keeps the sign-in area easy to read
		Brush.radialGradient(
			0f to Color(0xB8080618),
			0.6f to Color(0x70080618),
			1f to Color.Transparent,
			center = Offset(960f, 540f),
			radius = 760f,
		)
	}

	Box(Modifier.fillMaxSize()) {
		Stage {
			val time = clock.floatValue
			drawRect(sky, size = STAGE)
			fireworks.draw(this)
			place(city)
			drawBall(time, secondsToNewYear(LocalDateTime.now()))
			place(crowd)
			drawRect(shade, size = STAGE)
		}

		val now by rememberNow()
		val left = ceil(secondsToNewYear(now)).toInt()
		if (left in 1..10) {
			Text(
				text = left.toString(),
				color = Color(0x80FFD77A),
				fontSize = 340.sp,
				fontFamily = FontFamily.Serif,
				modifier = Modifier.align(Alignment.Center),
			)
		}
	}
}

@Suppress("MagicNumber")
private fun DrawScope.drawBall(time: Float, secondsLeft: Float) {
	// Starts down the pole a minute before midnight
	val fall = (1f - secondsLeft / 60f).coerceIn(0f, 1f)
	val center = Offset(BALL_X, BALL_TOP + (BALL_LOW - BALL_TOP) * fall)
	val glow = Brush.radialGradient(
		0f to Color(0xFFFFF0C8),
		1f to Color(0x00FFD77A),
		center = center,
		radius = 66f,
	)
	drawCircle(glow, radius = 66f, center = center, alpha = 0.55f + 0.14f * sin(time * 2.2f))
	drawCircle(Color(0xFFF3D999), radius = 18f, center = center)

	// Turning facets
	for (index in 0 until 60) {
		val ring = index / 10
		val latitude = (ring - 2.5f) / 3.2f
		val longitude = (index % 10) / 10f * 2f * PI.toFloat() + time * 0.5f + ring * 0.3f
		if (cos(longitude) < 0f) continue
		drawCircle(
			color = facetColors[index % facetColors.size],
			radius = 2.6f,
			center = center + Offset(sin(longitude) * sqrt(1f - latitude * latitude) * 16f, latitude * 16f),
			alpha = 0.65f + 0.3f * sin(longitude * 3f + index * 1.7f + time * 3f),
		)
	}
}

private val facetColors = listOf(Color.White, Color(0xFFFF96BE), Color(0xFF8CB8FF), Color(0xFFFFCD6E))
