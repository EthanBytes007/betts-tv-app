package org.jellyfin.androidtv.ui.settings.screen.about

import org.koin.compose.koinInject
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import org.jellyfin.androidtv.auth.repository.UserRepository
import org.jellyfin.androidtv.betts.BettsBetaButton
import org.jellyfin.androidtv.betts.BettsReopen
import org.jellyfin.androidtv.betts.BettsUpdater
import androidx.compose.runtime.collectAsState
import org.jellyfin.androidtv.betts.BettsLooks
import android.content.ClipData
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.jellyfin.androidtv.BuildConfig
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.list.ListButton
import org.jellyfin.androidtv.ui.base.list.ListSection
import org.jellyfin.androidtv.ui.navigation.LocalRouter
import org.jellyfin.androidtv.ui.navigation.focus.focusKey
import org.jellyfin.androidtv.ui.settings.Routes
import org.jellyfin.androidtv.ui.settings.composable.SettingsColumn
import org.jellyfin.androidtv.ui.settings.util.copyAction

@Composable
fun SettingsAboutScreen(launchedFromLogin: Boolean = false) {
	val router = LocalRouter.current
	val currentUser by koinInject<UserRepository>().currentUser.collectAsState()

	SettingsColumn {
		if (launchedFromLogin) item {
			ListSection(
				overlineContent = { Text(stringResource(R.string.pref_login).uppercase()) },
				headingContent = { Text(stringResource(R.string.pref_about_title)) },
			)
		} else item {
			ListSection(
				overlineContent = { Text(stringResource(R.string.settings).uppercase()) },
				headingContent = { Text(stringResource(R.string.pref_about_title)) },
			)
		}

		item {
			val heading = "${BettsLooks.settings.name} version"
			val caption = "${BuildConfig.VERSION_NAME} ${BuildConfig.BUILD_TYPE}"
			ListButton(
				leadingContent = { Icon(painterResource(R.drawable.ic_jellyfin), contentDescription = null) },
				headingContent = { Text(heading) },
				captionContent = { Text(caption) },
				onClick = copyAction(ClipData.newPlainText(heading, caption)),
				modifier = Modifier.focusKey("version")
			)
		}

		if (!launchedFromLogin) item {
			val updater = koinInject<BettsUpdater>()
			val scope = rememberCoroutineScope()
			var result by remember { mutableStateOf<String?>(null) }
			ListButton(
				leadingContent = { Icon(painterResource(R.drawable.ic_update), contentDescription = null) },
				headingContent = { Text("Check for updates") },
				captionContent = result?.let { { Text(it) } },
				onClick = {
					result = "Checking…"
					scope.launch {
						result = when (val answer = updater.check(ask = true)) {
							BettsUpdater.Answer.Newest -> "You have the newest version"
							BettsUpdater.Answer.NoAnswer -> "Couldn't check. Make sure the TV is online and try again."
							is BettsUpdater.Answer.Newer -> "Version ${answer.update.version} is ready. Go to the home screen to install it."
						}
					}
				},
				modifier = Modifier.focusKey("check_for_updates")
			)
		}

		if (!launchedFromLogin && currentUser?.policy?.isAdministrator == true) item { BettsBetaButton() }

		if (!launchedFromLogin && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) item {
			val context = LocalContext.current
			val reopen = remember(context) { BettsReopen(context.applicationContext) }
			var allowed by remember { mutableStateOf(reopen.allowed) }
			LifecycleResumeEffect(reopen) {
				allowed = reopen.allowed
				onPauseOrDispose { }
			}
			ListButton(
				leadingContent = { Icon(painterResource(R.drawable.ic_loop), contentDescription = null) },
				headingContent = { Text("Open again after updates") },
				captionContent = { Text(if (allowed) "On" else "Off. Needs Display over other apps") },
				onClick = { reopen.openSetting() },
				modifier = Modifier.focusKey("reopen")
			)
		}

		item {
			val heading = stringResource(R.string.pref_device_model)
			val caption = "${Build.MANUFACTURER} ${Build.MODEL}"
			ListButton(
				leadingContent = { Icon(painterResource(R.drawable.ic_tv), contentDescription = null) },
				headingContent = { Text(heading) },
				captionContent = { Text(caption) },
				onClick = copyAction(ClipData.newPlainText(heading, caption)),
				modifier = Modifier.focusKey("device_model")
			)
		}

		item {
			ListButton(
				leadingContent = { Icon(painterResource(R.drawable.ic_guide), contentDescription = null) },
				headingContent = { Text(stringResource(R.string.licenses_link)) },
				onClick = { router.push(Routes.LICENSES) },
				modifier = Modifier.focusKey(Routes.LICENSES)
			)
		}

		if (!launchedFromLogin) item {
			ListButton(
				leadingContent = { Icon(painterResource(R.drawable.ic_flask), contentDescription = null) },
				headingContent = { Text(stringResource(R.string.pref_developer_link)) },
				onClick = { router.push(Routes.DEVELOPER) },
				modifier = Modifier.focusKey(Routes.DEVELOPER)
			)
		}
	}
}
