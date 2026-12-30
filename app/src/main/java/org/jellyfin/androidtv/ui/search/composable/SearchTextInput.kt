package org.jellyfin.androidtv.ui.search.composable

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PlatformImeOptions
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.base.CircularProgressIndicator
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.JellyfinTheme
import org.jellyfin.androidtv.ui.base.LocalTextStyle
import org.jellyfin.androidtv.ui.base.ProvideTextStyle
import org.jellyfin.androidtv.ui.base.Text

private const val HINT_ALPHA = 0.7f
private const val HOLD_MS = 600L

/** Fills with the look's color when selected, like every button. */
@Composable
fun SearchTextInput(
	query: TextFieldValue,
	loading: Boolean,
	onQueryChange: (query: TextFieldValue) -> Unit,
	onQuerySubmit: () -> Unit,
	modifier: Modifier = Modifier,
	onVoice: (() -> Unit)? = null,
) {
	val interactionSource = remember { MutableInteractionSource() }
	var arrivedAt by remember { mutableLongStateOf(0L) }
	val focusManager = LocalFocusManager.current
	val focused by interactionSource.collectIsFocusedAsState()
	val colors = JellyfinTheme.colorScheme
	val (container, ink) = if (focused) colors.buttonFocused to colors.onButtonFocused else colors.button to colors.onButton

	ProvideTextStyle(LocalTextStyle.current.copy(color = ink, fontSize = 18.sp)) {
		BasicTextField(
			// The field only lets go by itself for some remotes, and not for the one on a phone
			modifier = modifier.onFocusChanged { if (it.isFocused) arrivedAt = SystemClock.uptimeMillis() }.onPreviewKeyEvent { event ->
				val direction = when (event.key) {
					Key.DirectionUp -> FocusDirection.Up
					Key.DirectionDown -> FocusDirection.Down
					// To the microphone, once the cursor can't go further
					Key.DirectionLeft if onVoice != null && query.selection.collapsed && query.selection.start == 0 -> FocusDirection.Left
					else -> return@onPreviewKeyEvent false
				}
				// Holding Up, or pressing it quickly, stops here instead of at the buttons above
				val hurried = event.nativeKeyEvent.repeatCount > 0 || SystemClock.uptimeMillis() - arrivedAt < HOLD_MS
				when {
					event.type != KeyEventType.KeyDown -> Unit
					hurried && direction == FocusDirection.Up -> arrivedAt = SystemClock.uptimeMillis()
					else -> focusManager.moveFocus(direction)
				}
				true
			},
			value = query,
			singleLine = true,
			interactionSource = interactionSource,
			onValueChange = onQueryChange,
			keyboardActions = KeyboardActions(
				onDone = { onQuerySubmit() },
				onSearch = { onQuerySubmit() },
				onSend = { onQuerySubmit() },
				// How a TV keyboard says that its microphone was pressed
				onGo = { onVoice?.invoke() ?: onQuerySubmit() },
			),
			keyboardOptions = KeyboardOptions.Default.copy(
				keyboardType = KeyboardType.Text,
				imeAction = ImeAction.Search,
				autoCorrectEnabled = true,
				// Asks the keyboard to leave voice to this page, like the search box in Google's own TV library
				platformImeOptions = onVoice?.let { PlatformImeOptions("voiceDismiss") },
				// Note: Compose does not support a press to open functionality (yet?) or programmatic keyboard activation so we can only
				// use the show on focus behavior. Unfortunately this does not work great with some vendors like Amazon.
				// In addition, this boolean cannot be unset with the (stateless) BasicTextField implementation we're using
				showKeyboardOnFocus = true,
			),
			textStyle = LocalTextStyle.current,
			cursorBrush = SolidColor(ink),
			decorationBox = { innerTextField ->
				Row(
					verticalAlignment = Alignment.CenterVertically,
					modifier = Modifier
						.background(container, CircleShape)
						.height(48.dp)
						.padding(horizontal = 18.dp)
				) {
					Icon(ImageVector.vectorResource(R.drawable.ic_search), contentDescription = null, tint = ink, modifier = Modifier.size(24.dp))
					Spacer(Modifier.width(12.dp))
					Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
						if (query.text.isEmpty()) Text(stringResource(R.string.betts_search_hint), color = ink.copy(alpha = HINT_ALPHA), maxLines = 1)
						innerTextField()
					}
					if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = ink)
				}
			}
		)
	}
}
