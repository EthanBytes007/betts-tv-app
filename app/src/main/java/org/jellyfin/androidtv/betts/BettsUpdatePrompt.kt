package org.jellyfin.androidtv.betts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import org.jellyfin.androidtv.ui.base.JellyfinTheme
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.button.Button
import org.jellyfin.androidtv.ui.base.dialog.DialogBase
import org.koin.compose.koinInject

/** Offers a new version of the app. It's only on the home screen, so it never interrupts a movie. */
@Composable
fun BettsUpdatePrompt() {
	val updater = koinInject<BettsUpdater>()
	val state by updater.state.collectAsState()
	val lifecycleOwner = LocalLifecycleOwner.current

	// Carries on by itself after the setting has been turned on
	LaunchedEffect(lifecycleOwner) {
		lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) { updater.resumeIfAllowed() }
	}

	DialogBase(visible = state !is BettsUpdater.State.Idle, onDismissRequest = updater::later) {
		when (val current = state) {
			BettsUpdater.State.Idle -> Unit
			is BettsUpdater.State.Available -> if (BettsVersion.read(current.update.version) < BettsChannel.installed) Message(
				title = "Go back to ${BettsLooks.settings.name} ${current.update.version}?",
				text = "This takes the TV off the beta. You stay signed in and keep your settings.",
				small = "The app closes to change versions, then ${if (updater.opensAgain) "opens again by itself." else "you can open it again."}",
				action = "Go back" to { updater.install(current.update) },
				other = "Later" to updater::later,
			) else Message(
				title = "${BettsLooks.settings.name} ${current.update.version} is ready",
				notes = readNotes(current.update.notes),
				small = "The app closes to update, then ${if (updater.opensAgain) "opens again by itself." else "you can open it again."}",
				action = "Update now" to { updater.install(current.update) },
				other = "Later" to updater::later,
			)

			is BettsUpdater.State.NeedsPermission -> Message(
				title = "One setting first",
				text = "Android needs your OK before this app can install its own updates. " +
					"On the next screen, turn on ${BettsLooks.settings.name}, then press Back. You only do this once.",
				action = "Open the setting" to { updater.openPermission() },
				other = "Later" to updater::later,
			)

			is BettsUpdater.State.OffersReopen -> Message(
				title = "Open again after updates?",
				text = "Android closes the app to update it. To let ${BettsLooks.settings.name} open again by itself, turn it on under Display over other apps, then press Back. " +
					"It's only used for this, and you're only asked once.",
				action = "Open the setting" to { updater.answerReopen(true) },
				other = "No thanks" to { updater.answerReopen(false) },
			)

			is BettsUpdater.State.Downloading -> Message(title = "Downloading ${current.update.version}", progress = current.progress)
			is BettsUpdater.State.Installing -> Message(title = "Installing ${current.update.version}", text = "When your TV asks, choose Update.")
			is BettsUpdater.State.Failed -> Message(
				title = "The update didn't work",
				text = current.message,
				action = "Try again" to { updater.install(current.update) },
				other = "Later" to updater::later,
			)
		}
	}
}

/** The changes under their headings. */
@Suppress("MagicNumber")
@Composable
private fun Notes(notes: List<BettsNotes>) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
	for (part in notes) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
		if (part.heading != null) Text(part.heading, color = BettsLooks.colors.lamp, fontSize = 14.sp, fontWeight = FontWeight.W600)
		for (line in part.lines) Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
			Text("•", color = Color(0x99FFFFFF), fontSize = 15.sp, lineHeight = 20.sp)
			Text(line, color = Color(0xDBFFFFFF), fontSize = 15.sp, lineHeight = 20.sp)
		}
	}
}

@Suppress("MagicNumber")
@Composable
private fun Message(
	title: String,
	text: String? = null,
	notes: List<BettsNotes> = emptyList(),
	small: String? = null,
	progress: Float? = null,
	action: Pair<String, () -> Unit>? = null,
	other: Pair<String, () -> Unit>? = null,
) {
	// Each message gets the remote's attention, not only the first
	val focusRequester = remember { FocusRequester() }
	LaunchedEffect(title) { if (action != null) focusRequester.requestFocus() }

	Column(
		verticalArrangement = Arrangement.spacedBy(14.dp),
		modifier = Modifier
			.width(500.dp)
			.background(JellyfinTheme.colorScheme.surface, RoundedCornerShape(16.dp))
			.padding(28.dp),
	) {
		Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
		if (text != null) Text(text, color = Color(0xDBFFFFFF), fontSize = 15.sp, lineHeight = 21.sp)
		if (notes.isNotEmpty()) Notes(notes)
		if (small != null) Text(small, color = Color(0x99FFFFFF), fontSize = 13.sp, lineHeight = 18.sp)
		if (progress != null) {
			Box(Modifier.fillMaxWidth().height(6.dp).background(Color(0x59FFFFFF), CircleShape)) {
				Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(BettsLooks.colors.lamp, CircleShape))
			}
		}
		if (action != null) {
			Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 6.dp)) {
				Button(onClick = action.second, modifier = Modifier.focusRequester(focusRequester)) { Text(action.first, fontWeight = FontWeight.W600) }
				if (other != null) Button(onClick = other.second) { Text(other.first, fontWeight = FontWeight.W600) }
			}
		}
	}
}
