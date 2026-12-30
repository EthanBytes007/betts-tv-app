package org.jellyfin.androidtv.ui.search.composable

import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.betts.BettsVoice
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.JellyfinTheme
import org.jellyfin.androidtv.ui.base.button.IconButton
import org.jellyfin.androidtv.ui.base.button.IconButtonDefaults
import org.jellyfin.androidtv.util.speech.SpeechRecognizerStatus
import org.jellyfin.androidtv.util.speech.rememberSpeechRecognizer

@Composable
fun SearchVoiceInput(
	onQueryChange: (query: String) -> Unit,
	onHeard: (guesses: List<String>) -> Unit,
	onListening: (Boolean) -> Unit,
	likely: () -> List<String>,
	modifier: Modifier = Modifier,
) {
	val context = LocalContext.current
	val recognizer = rememberSpeechRecognizer(
		onResult = onHeard,
		likely = likely,
		onPartialResult = { query ->
			onQueryChange(query)
		},
		onError = { status ->
			val string = when (status) {
				is SpeechRecognizerStatus.Error -> R.string.speech_error_unknown
				is SpeechRecognizerStatus.PermissionDenied -> R.string.speech_error_no_permission

				SpeechRecognizerStatus.Unavailable -> R.string.speech_error_unavailable
				SpeechRecognizerStatus.NothingHeard -> R.string.betts_voice_nothing_heard

				SpeechRecognizerStatus.Idle,
				is SpeechRecognizerStatus.Listening,
				SpeechRecognizerStatus.RequestingPermission -> null
			}

			if (string != null) {
				Toast.makeText(context, context.getString(string), Toast.LENGTH_LONG).show()
			}
		}
	)

	val listening = recognizer.status is SpeechRecognizerStatus.Listening
	LaunchedEffect(listening) { onListening(listening) }

	// Asked for with a button elsewhere. The microphone takes the selection, which also closes the keyboard
	val button = remember { FocusRequester() }
	LaunchedEffect(BettsVoice.asked) {
		if (!BettsVoice.asked) return@LaunchedEffect
		withFrameNanos { }
		// Coming from below, the first one ends up in the text field, where the selection was last
		button.requestFocus()
		withFrameNanos { }
		button.requestFocus()
		BettsVoice.asked = false
		if (recognizer.status !is SpeechRecognizerStatus.Listening) recognizer.startListening()
	}

	Box(modifier = modifier.wrapContentSize(), contentAlignment = Alignment.Center) {
		// Draw pulsing background
		if (recognizer.status is SpeechRecognizerStatus.Listening) {
			val infiniteTransition = rememberInfiniteTransition()
			val scale by infiniteTransition.animateFloat(
				initialValue = 1f,
				targetValue = 1.4f,
				animationSpec = infiniteRepeatable(
					animation = tween(durationMillis = 800, easing = LinearEasing),
					repeatMode = RepeatMode.Reverse
				)
			)

			Box(
				modifier = Modifier
					.matchParentSize()
					.scale(scale)
					.background(JellyfinTheme.colorScheme.recording.copy(alpha = 0.2f), shape = IconButtonDefaults.Shape)
			)
		}

		val colors = IconButtonDefaults.colors().let {
			if (recognizer.status is SpeechRecognizerStatus.Listening) it.copy(
				containerColor = JellyfinTheme.colorScheme.recording,
				contentColor = JellyfinTheme.colorScheme.onRecording,
				focusedContainerColor = JellyfinTheme.colorScheme.recording,
				focusedContentColor = JellyfinTheme.colorScheme.onRecording,
			) else it
		}

		IconButton(
			onClick = {
				if (recognizer.status is SpeechRecognizerStatus.Listening) recognizer.stopListening()
				else recognizer.startListening()
			},
			enabled = recognizer.status !is SpeechRecognizerStatus.Unavailable &&
				recognizer.status != SpeechRecognizerStatus.PermissionDenied(false),
			colors = colors,
			modifier = Modifier.focusRequester(button).onFocusChanged {
				// Stop on blur
				if (!it.isFocused && recognizer.status is SpeechRecognizerStatus.Listening) recognizer.stopListening()
			}
		) {
			Icon(
				imageVector = ImageVector.vectorResource(R.drawable.ic_microphone),
				contentDescription = stringResource(R.string.betts_voice_search),
				modifier = Modifier.size(28.dp)
			)
		}
	}
}
