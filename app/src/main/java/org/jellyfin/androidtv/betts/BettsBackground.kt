package org.jellyfin.androidtv.betts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import org.jellyfin.androidtv.R

/** Behind every page without artwork: a glow from the top, with velvet curtains at the theatre. */
@Suppress("MagicNumber")
@Composable
fun BettsPageBackground() {
	val season = rememberBettsSeason()
	val look = if (season == BettsSeason.THEATRE) BettsLook.theatre else BettsPalette.HOLIDAY

	Box(Modifier.fillMaxSize().background(look.background)) {
		Canvas(Modifier.fillMaxSize()) {
			// The very first frame can be empty, and a glow without a size crashes
			if (size.width <= 0f) return@Canvas
			// Wide and shallow, as on the web, so it has faded out where the curtains end
			scale(1f, size.height * 0.525f / (size.width * 0.9f), pivot = Offset.Zero) {
				drawCircle(
					Brush.radialGradient(
						0f to look.glow,
						1f to Color.Transparent,
						center = Offset(size.width / 2f, 0f),
						radius = size.width * 0.9f,
					),
					radius = size.width * 0.9f,
					center = Offset(size.width / 2f, 0f),
				)
			}
		}
		if (season == BettsSeason.THEATRE) {
			Image(
				painter = painterResource(R.drawable.betts_theatre_house),
				contentDescription = null,
				contentScale = ContentScale.FillBounds,
				modifier = Modifier.fillMaxWidth().fillMaxHeight(0.56f),
			)
		}
	}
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

/** December's fairy lights along the top of every page. They only blink on the home screen. */
@Suppress("MagicNumber")
@Composable
fun BettsLights() {
	if (rememberBettsSeason() != BettsSeason.CHRISTMAS) return

	listOf(R.drawable.betts_christmas_wire, R.drawable.betts_christmas_lights_a, R.drawable.betts_christmas_lights_b).forEach { layer ->
		Image(
			painter = painterResource(layer),
			contentDescription = null,
			contentScale = ContentScale.FillBounds,
			modifier = Modifier.fillMaxWidth().height(27.dp),
		)
	}
}
