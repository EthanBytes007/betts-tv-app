package org.jellyfin.androidtv.ui.settings.screen

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.jellyfin.androidtv.BuildConfig
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.auth.repository.UserRepository
import org.jellyfin.androidtv.betts.BettsLooks
import org.jellyfin.androidtv.betts.BettsSettingsIcon
import org.jellyfin.androidtv.betts.quit
import org.jellyfin.androidtv.ui.base.ProfilePicture
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.list.ListButton
import org.jellyfin.androidtv.ui.base.list.ListSection
import org.jellyfin.androidtv.ui.navigation.LocalRouter
import org.jellyfin.androidtv.ui.navigation.focus.focusKey
import org.jellyfin.androidtv.ui.playback.MediaManager
import org.jellyfin.androidtv.ui.settings.Routes
import org.jellyfin.androidtv.ui.settings.composable.SettingsColumn
import org.jellyfin.androidtv.util.apiclient.getUrl
import org.jellyfin.androidtv.util.apiclient.primaryImage
import org.jellyfin.sdk.api.client.ApiClient
import org.koin.compose.koinInject

@Suppress("MagicNumber")
@Composable
fun SettingsMainScreen() {
	val currentUser by koinInject<UserRepository>().currentUser.collectAsState()

	val api = koinInject<ApiClient>()
	val name = BettsLooks.settings.name
	val media = koinInject<MediaManager>()
	val activity = LocalActivity.current

	SettingsColumn {
		item {
			ListSection(
				overlineContent = { Text(name.uppercase()) },
				headingContent = { Text(stringResource(R.string.settings)) },
				captionContent = currentUser?.name?.let { { Text("Signed in as $it") } },
				trailingContent = {
					ProfilePicture(
						url = currentUser?.primaryImage?.getUrl(api),
						iconPadding = PaddingValues(10.dp),
						modifier = Modifier.size(44.dp).clip(CircleShape).background(Color(0x1FFFFFFF)),
					)
				},
			)
		}

		item { Page(R.drawable.ic_users, "Profiles & sign-in", "Who picks a profile on this TV", Routes.AUTHENTICATION) }
		item { Page(R.drawable.ic_adjust, "Appearance", "Home screen, libraries, clock and backdrops", Routes.CUSTOMIZATION) }
		if (currentUser?.policy?.isAdministrator == true) item { Page(R.drawable.ic_palette, "Themes", BettsLooks.now().name, Routes.LOOK) }
		item { Page(R.drawable.ic_photos, stringResource(R.string.pref_screensaver), "What shows when nobody is watching", Routes.CUSTOMIZATION_SCREENSAVER) }
		item { Page(R.drawable.ic_play, stringResource(R.string.pref_playback), "Video, sound, subtitles and what plays next", Routes.PLAYBACK) }
		item { Page(R.drawable.ic_error, "Problem reports", "What this TV sends when something breaks", Routes.TELEMETRY) }
		item { Page(R.drawable.ic_jellyfin, "About $name", "Version ${BuildConfig.VERSION_NAME} and updates", Routes.ABOUT) }
		item {
			ListButton(
				leadingContent = { BettsSettingsIcon(R.drawable.ic_power) },
				headingContent = { Text("Quit $name") },
				captionContent = { Text("Closes the app completely, so it starts fresh next time") },
				onClick = {
					media.clearAudioQueue()
					activity?.quit()
				},
				modifier = Modifier.focusKey("quit"),
			)
		}
	}
}

@Composable
private fun Page(icon: Int, title: String, about: String, route: String) {
	val router = LocalRouter.current

	ListButton(
		leadingContent = { BettsSettingsIcon(icon) },
		headingContent = { Text(title) },
		captionContent = { Text(about) },
		onClick = { router.push(route) },
		modifier = Modifier.focusKey(route),
	)
}
