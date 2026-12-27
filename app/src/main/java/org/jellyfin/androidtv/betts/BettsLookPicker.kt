package org.jellyfin.androidtv.betts

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.button.IconButton
import org.jellyfin.androidtv.ui.base.form.RadioButton
import org.jellyfin.androidtv.ui.base.list.ListButton
import org.jellyfin.androidtv.ui.base.list.ListSection
import org.jellyfin.androidtv.ui.navigation.ProvideRouter
import org.jellyfin.androidtv.ui.navigation.focus.focusKey
import org.jellyfin.androidtv.ui.settings.Routes
import org.jellyfin.androidtv.ui.settings.composable.SettingsColumn
import org.jellyfin.androidtv.ui.settings.composable.SettingsDialog
import org.jellyfin.androidtv.ui.settings.routes

/** Lets an administrator change the look of this TV by hand. */
@Composable
fun BettsLookButton() {
	var open by remember { mutableStateOf(false) }

	IconButton(onClick = { open = true }) {
		Icon(ImageVector.vectorResource(R.drawable.ic_palette), contentDescription = "Themes")
	}

	ProvideRouter(routes, Routes.MAIN) {
		SettingsDialog(visible = open, onDismissRequest = { open = false }) { BettsLookList() }
	}
}

/** Stays open after a choice, so the looks can be compared with the page behind it. */
@Composable
private fun BettsLookList() {
	val picked = BettsLooks.picked?.takeIf { id -> BettsLooks.all.any { it.id == id } }

	SettingsColumn {
		item {
			ListSection(
				overlineContent = { Text(BettsLooks.settings.name.uppercase()) },
				headingContent = { Text("Themes") },
				captionContent = { Text("Changes this TV only, for everyone who uses it") },
			)
		}

		item {
			ListButton(
				headingContent = { Text("Automatic") },
				captionContent = { Text("Follows the holidays. Today: ${BettsLooks.scheduled?.name.orEmpty()}") },
				trailingContent = { RadioButton(checked = picked == null) },
				onClick = { BettsLooks.pick(null) },
				modifier = Modifier.focusKey("look_automatic", initialFocus = picked == null),
			)
		}

		items(BettsLooks.all, key = { it.id }) { look ->
			ListButton(
				headingContent = { Text(look.name) },
				trailingContent = { RadioButton(checked = picked == look.id) },
				onClick = { BettsLooks.pick(look.id) },
				modifier = Modifier.focusKey("look_${look.id}", initialFocus = picked == look.id),
			)
		}
	}
}
