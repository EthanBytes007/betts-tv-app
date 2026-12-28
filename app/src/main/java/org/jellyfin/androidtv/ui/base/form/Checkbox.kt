package org.jellyfin.androidtv.ui.base.form

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.jellyfin.androidtv.ui.base.JellyfinTheme

/** On or off, drawn as a switch. */
@Suppress("MagicNumber")
@Composable
fun Checkbox(
	checked: Boolean,
	modifier: Modifier = Modifier,
	containerColor: Color = JellyfinTheme.colorScheme.selectionControl,
	activeContainerColor: Color = JellyfinTheme.colorScheme.selectionControlActive,
	contentColor: Color = Color.White,
) {
	val track by animateColorAsState(if (checked) activeContainerColor else containerColor, label = "Switch track")
	val place by animateFloatAsState(if (checked) 1f else 0f, label = "Switch knob")

	Canvas(modifier.size(width = 36.dp, height = 20.dp)) {
		drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2f))
		val radius = size.height / 2f - 2.5.dp.toPx()
		val edge = size.height / 2f
		drawCircle(contentColor, radius, Offset(edge + (size.width - 2f * edge) * place, edge))
	}
}
