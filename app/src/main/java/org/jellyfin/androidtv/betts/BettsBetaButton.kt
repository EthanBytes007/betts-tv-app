package org.jellyfin.androidtv.betts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.form.Checkbox
import org.jellyfin.androidtv.ui.base.list.ListButton
import org.jellyfin.androidtv.ui.navigation.focus.focusKey
import org.jellyfin.sdk.api.client.ApiClient
import org.koin.compose.koinInject

/** Puts this TV on beta updates, or takes it off them again. Only for administrators. */
@Composable
fun BettsBetaButton() {
	val updater = koinInject<BettsUpdater>()
	val api = koinInject<ApiClient>()
	val scope = rememberCoroutineScope()
	var checking by remember { mutableStateOf<Job?>(null) }
	var result by remember { mutableStateOf<String?>(null) }
	val beta = BettsChannel.beta

	ListButton(
		leadingContent = { Icon(painterResource(R.drawable.ic_flask), contentDescription = null) },
		headingContent = { Text("Beta updates") },
		captionContent = { Text(result ?: if (beta) "This TV gets new versions early" else "Get new versions early on this TV. They can have bugs.") },
		trailingContent = { Checkbox(checked = beta) },
		onClick = {
			val wanted = !beta
			BettsChannel.change(wanted)
			BettsLooks.channelChanged()
			checking?.cancel()
			result = "Checking…"
			checking = scope.launch {
				result = when (val answer = updater.check(ask = true)) {
					is BettsUpdater.Answer.Newer -> "Version ${answer.update.version} is ready. Go to the home screen to install it."
					BettsUpdater.Answer.NoAnswer -> "Couldn't check for updates. Make sure the TV is online."
					BettsUpdater.Answer.Newest -> when {
						wanted -> "On. There's no newer beta right now."
						BettsChannel.installed.isBeta -> "Off. This TV moves to the next normal version when it comes out."
						else -> "Off. This TV gets normal updates."
					}
				}
				BettsLooks.refresh(api)
			}
		},
		modifier = Modifier.focusKey("beta_updates"),
	)
}
