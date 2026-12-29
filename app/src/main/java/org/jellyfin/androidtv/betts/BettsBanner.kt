package org.jellyfin.androidtv.betts

import androidx.compose.runtime.key
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.delay
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.button.Button
import org.koin.compose.koinInject
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

/** How tall the banner is below the toolbar. The top of the first row shows underneath. */
val BettsBannerHeight = 285.dp

private const val PRELOAD_WAIT_MS = 1_500L
private const val DETAILS_TIMES = 3
private val SOFT_WHITE = Color(0xDBFFFFFF)

/** Which title is showing. Shared by the full-screen picture and the text on top of it. */
class BettsBannerState {
	var titles by mutableStateOf(emptyList<BettsTitle>())
		private set
	var index by mutableIntStateOf(0)
		private set

	/** Some looks add a slide in front, so slide numbers are one ahead of [titles]. */
	var extraSlide by mutableStateOf(false)
		private set

	/** Opens on the extra slide when it appears, and stays on the same title when it goes. */
	fun showExtraSlide(show: Boolean) {
		if (show == extraSlide) return
		extraSlide = show
		index = if (show) 0 else (index - 1).coerceAtLeast(0)
	}

	val count get() = titles.size + (if (extraSlide) 1 else 0)

	/** The title on show, or null while it's the look's extra slide. */
	val current get() = titles.getOrNull(if (extraSlide) index - 1 else index)

	/** The title after this one. */
	val upcoming get() = if (count < 2) null else titles.getOrNull((index + 1) % count - (if (extraSlide) 1 else 0))

	/** Keeps the same title on show when the list is refreshed. */
	fun update(new: List<BettsTitle>) {
		if (new == titles) return
		val showing = current?.id
		titles = new
		val position = new.indexOfFirst { it.id == showing }
		index = when {
			position >= 0 -> position + (if (extraSlide) 1 else 0)
			// The one on show is gone, so the next one takes its place instead of starting over
			else -> index.coerceIn(0, (count - 1).coerceAtLeast(0))
		}
	}

	fun move(by: Int) {
		if (count > 0) index = (index + by).mod(count)
	}
}

/** The full-screen picture behind the banner. */
@Suppress("MagicNumber")
@Composable
fun BettsBannerPicture(state: BettsBannerState, modifier: Modifier = Modifier) {
	val look = rememberBettsLook()
	val night = look.colors.background
	val context = LocalContext.current
	val loader = koinInject<ImageLoader>()

	// Fetches the next picture early, so it's there when its turn comes
	LaunchedEffect(state.index, state.titles) {
		val next = state.upcoming ?: return@LaunchedEffect
		delay(PRELOAD_WAIT_MS)
		listOfNotNull(next.backdropUrl, next.logoUrl).forEach { loader.enqueue(ImageRequest.Builder(context).data(it).build()) }
	}

	// The extra slide moves by itself, and everything else can be kept as one finished picture
	Box(
		modifier
			.fillMaxSize()
			.graphicsLayer { compositingStrategy = if (state.current == null) CompositingStrategy.Auto else CompositingStrategy.Offscreen }
	) {
		Crossfade(
			targetState = state.current?.backdropUrl,
			animationSpec = tween(durationMillis = 900),
			label = "BettsBannerPicture",
		) { url ->
			if (url == null) {
				// The extra slide shows the whole sign-in scene
				BettsStage(look, look.signIn)
			} else {
				AsyncImage(
					model = url,
					imageLoader = loader,
					contentDescription = null,
					contentScale = ContentScale.Crop,
					alignment = BiasAlignment(0f, -0.56f),
					modifier = Modifier.fillMaxSize(),
				)
			}
		}

		// Dark at the left for the text, at the top for the toolbar and at the bottom for the rows
		Box(
			Modifier
				.fillMaxSize()
				.background(Brush.horizontalGradient(0f to Color(0xD9000000), 0.4f to Color(0x80000000), 0.72f to Color.Transparent))
				.background(
					Brush.verticalGradient(
						0f to Color(0x99000000),
						0.24f to Color.Transparent,
						0.5f to Color.Transparent,
						0.74f to night.copy(alpha = 0.88f),
						1f to night,
					)
				)
		)
	}
}

/** The words and buttons. Left and right step through the titles. */
@Suppress("MagicNumber")
@Composable
fun BettsBanner(
	state: BettsBannerState,
	focusRequester: FocusRequester,
	active: Boolean,
	onPlay: (BettsTitle) -> Unit,
	onDetails: (UUID) -> Unit,
	onDown: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val title = state.current
	val look = rememberBettsLook()
	var detailsFocused by remember { mutableStateOf(false) }
	// How many titles someone went forward themselves. Left goes back through those, and then opens the menu.
	var ahead by remember { mutableIntStateOf(0) }

	LaunchedEffect(state.index, state.count, active, detailsFocused) {
		if (!active || state.count < 2) return@LaunchedEffect
		// Someone on "More info" gets longer, so it doesn't open a different title. But it doesn't stay forever.
		delay(BettsLooks.settings.bannerSeconds.seconds * (if (detailsFocused) DETAILS_TIMES else 1))
		if (detailsFocused) focusRequester.requestFocus()
		ahead = 0
		state.move(1)
	}

	// A title without "More info" can't have it selected
	LaunchedEffect(title?.playable) { if (title?.playable != true) detailsFocused = false }

	fun step(by: Int) {
		focusRequester.requestFocus()
		ahead += by
		state.move(by)
	}

	Box(
		modifier
			.fillMaxWidth()
			.height(BettsBannerHeight)
			.padding(horizontal = 48.dp)
			.padding(bottom = 18.dp)
	) {
		Column(Modifier.align(Alignment.BottomStart)) {
			// Every title has its own, so nothing of the one before can stay behind
			if (title == null) SlideWords(look) else key(title.id) { TitleWords(title) }

			Spacer(Modifier.height(14.dp))

			Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
				Button(
					onClick = {
						when {
							title == null -> state.move(1)
							title.playable -> onPlay(title)
							else -> onDetails(title.id)
						}
					},
					modifier = Modifier
						.focusRequester(focusRequester)
						.onDirection(
							left = { if (ahead > 0) step(-1) else BettsDrawer.openFromEdge() },
							right = if (title?.playable == true) null else ({ step(1) }),
							down = onDown,
						),
				) {
					if (title?.playable == true) {
						Icon(
							imageVector = ImageVector.vectorResource(R.drawable.ic_play),
							contentDescription = null,
							modifier = Modifier.size(18.dp),
						)
						Spacer(Modifier.width(8.dp))
					}
					Text(
						text = when {
							title == null -> look.slide?.button.orEmpty()
							!title.playable -> "See episodes"
							title.started -> "Resume"
							else -> "Play"
						},
						fontWeight = FontWeight.W600,
					)
				}

				if (title?.playable == true) {
					Button(
						onClick = { onDetails(title.id) },
						modifier = Modifier
							.onFocusChanged { detailsFocused = it.hasFocus }
							.onDirection(right = { step(1) }, down = onDown),
					) {
						Text("More info", fontWeight = FontWeight.W600)
					}
				}
			}
		}

		if (state.count > 1) {
			Row(
				horizontalArrangement = Arrangement.spacedBy(6.dp),
				verticalAlignment = Alignment.CenterVertically,
				modifier = Modifier
					.align(Alignment.BottomEnd)
					.padding(bottom = 14.dp),
			) {
				repeat(state.count) { dot ->
					val on = dot == state.index
					Box(
						Modifier
							.size(width = if (on) 20.dp else 7.dp, height = 7.dp)
							.background(if (on) Color.White else Color(0x73FFFFFF), CircleShape)
					)
				}
			}
		}
	}
}

@Suppress("MagicNumber")
@Composable
private fun TitleWords(title: BettsTitle) {
	Tag(title.tag)
	Spacer(Modifier.height(10.dp))

	// The name stands in until the logo has loaded, and stays if there isn't one
	var logoReady by remember(title.id) { mutableStateOf(false) }
	Box(Modifier.height(66.dp), contentAlignment = Alignment.BottomStart) {
		if (!logoReady) {
			Text(
				text = title.name,
				color = Color.White,
				fontSize = 34.sp,
				fontWeight = FontWeight.Bold,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
				modifier = Modifier.widthIn(max = 560.dp),
			)
		}
		if (title.logoUrl != null) {
			AsyncImage(
				model = title.logoUrl,
				imageLoader = koinInject(),
				contentDescription = title.name,
				contentScale = ContentScale.Fit,
				alignment = Alignment.BottomStart,
				onSuccess = { logoReady = true },
				modifier = Modifier.size(width = 300.dp, height = 66.dp),
			)
		}
	}

	if (title.meta.isNotEmpty()) {
		Spacer(Modifier.height(8.dp))
		Text(
			text = title.meta,
			color = SOFT_WHITE,
			fontSize = 14.sp,
			fontWeight = FontWeight.W600,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
			modifier = Modifier.widthIn(max = 480.dp),
		)
	}
	if (title.overview != null) {
		Spacer(Modifier.height(6.dp))
		Text(
			text = title.overview,
			color = SOFT_WHITE,
			fontSize = 13.sp,
			lineHeight = 18.sp,
			maxLines = 2,
			overflow = TextOverflow.Ellipsis,
			modifier = Modifier.widthIn(max = 480.dp),
		)
	}
}

@Suppress("MagicNumber")
@Composable
private fun SlideWords(look: BettsLook) {
	val slide = look.slide ?: return
	val now by rememberNow()
	if (slide.label != null) {
		Tag(slide.label)
		Spacer(Modifier.height(10.dp))
	}
	Text(slide.title, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
	val line = if (look.countdown) newYearCountdown(now) else look.greeting
	if (line != null) {
		Spacer(Modifier.height(6.dp))
		Text(line, color = look.colors.lamp, fontSize = 22.sp, fontWeight = FontWeight.W600)
	}
}

/** The small label above a title: a pill, or an admission ticket if the look asks for one. */
@Suppress("MagicNumber")
@Composable
private fun Tag(text: String) {
	val label = rememberBettsLook().label
	val size = BettsLooks.settings.labels.size
	val shape = if (label.ticket) TicketShape else CircleShape

	Text(
		text = text,
		color = label.text,
		fontSize = (12 * size).sp,
		maxLines = 1,
		overflow = TextOverflow.Ellipsis,
		fontWeight = if (label.ticket) FontWeight.Bold else FontWeight.W600,
		modifier = Modifier
			.background(if (label.colors.size > 1) Brush.verticalGradient(label.colors) else SolidColor(label.colors.first()), shape)
			.padding(horizontal = (if (label.ticket) 13 else 10).dp * size, vertical = (if (label.ticket) 3 else 2).dp * size),
	)
}

/** A rectangle with a half circle punched out of each end. */
@Suppress("MagicNumber")
private val TicketShape = GenericShape { size, _ ->
	val notch = size.height * 0.2f
	val middle = size.height / 2f
	moveTo(0f, 0f)
	lineTo(size.width, 0f)
	lineTo(size.width, middle - notch)
	arcTo(Rect(Offset(size.width, middle), notch), 270f, -180f, false)
	lineTo(size.width, size.height)
	lineTo(0f, size.height)
	lineTo(0f, middle + notch)
	arcTo(Rect(Offset(0f, middle), notch), 90f, -180f, false)
	close()
}

private fun Modifier.onDirection(
	left: (() -> Unit)? = null,
	right: (() -> Unit)? = null,
	down: (() -> Unit)? = null,
) = onPreviewKeyEvent { event ->
	val action = when (event.key) {
		Key.DirectionLeft -> left
		Key.DirectionRight -> right
		Key.DirectionDown -> down
		else -> null
	}
	if (action != null && event.type == KeyEventType.KeyDown) action()
	action != null
}
