package org.jellyfin.androidtv.betts

import android.content.Context
import android.util.AttributeSet
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.ui.base.CircularProgressIndicator

/** The film countdown that turns while something loads. A plain ring if the look has no pictures for it. */
@Suppress("MagicNumber")
@Composable
fun BettsLoading(modifier: Modifier = Modifier) {
	val look = rememberBettsLook()
	val pictures by produceState<List<ImageBitmap?>?>(null, look.id, look.version) {
		value = withContext(Dispatchers.IO) { listOf("leader.webp", "leader-hand.webp").map { BettsLooks.sharedPicture(look, it) } }
	}
	val turn by rememberInfiniteTransition(label = "BettsLoading").animateFloat(
		initialValue = 0f,
		targetValue = 360f,
		animationSpec = infiniteRepeatable(tween(durationMillis = 1_000, easing = LinearEasing)),
		label = "BettsLoadingTurn",
	)

	val found = pictures ?: return
	val (face, hand) = found
	Box(modifier) {
		if (face != null && hand != null) {
			Image(face, contentDescription = null, modifier = Modifier.fillMaxSize())
			Image(hand, contentDescription = null, modifier = Modifier.fillMaxSize().graphicsLayer { rotationZ = turn })
		} else {
			CircularProgressIndicator(Modifier.fillMaxSize(), color = look.colors.lamp)
		}
	}
}

/** [BettsLoading] for screens that aren't made with Compose. It waits a moment, so quick loads don't flash. */
class BettsLoadingView @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
	defStyle: Int = 0,
) : AbstractComposeView(context, attrs, defStyle) {
	var shown by mutableStateOf(true)

	@Suppress("MagicNumber")
	@Composable
	override fun Content() {
		if (!shown) return
		var late by remember { mutableStateOf(false) }
		LaunchedEffect(Unit) {
			delay(300)
			late = true
		}
		Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
			if (late) BettsLoading(Modifier.size(76.dp))
		}
	}
}
