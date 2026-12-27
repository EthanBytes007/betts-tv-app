package org.jellyfin.androidtv.betts

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.form.RadioButton
import org.jellyfin.androidtv.ui.base.list.ListButton
import org.jellyfin.androidtv.ui.base.list.ListSection
import org.jellyfin.androidtv.ui.navigation.focus.focusKey
import org.jellyfin.androidtv.ui.settings.composable.SettingsColumn

/**
 * Changes the look of this TV by hand. Only administrators find it in the settings. It stays open
 * after a choice, so the looks can be compared with the page behind it.
 */
@Composable
fun BettsLookScreen() {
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
