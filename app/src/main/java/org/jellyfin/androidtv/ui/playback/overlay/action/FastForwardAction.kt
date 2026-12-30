package org.jellyfin.androidtv.ui.playback.overlay.action

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.leanback.widget.PlaybackControlsRow
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.preference.UserSettingPreferences
import org.jellyfin.androidtv.ui.playback.overlay.VideoPlayerAdapter
import org.koin.java.KoinJavaComponent.get

/** Shows how far it skips. A length without an icon of its own keeps the arrows. */
@Suppress("MagicNumber")
class FastForwardAction(context: Context) : PlaybackControlsRow.FastForwardAction(context), AndroidAction {
	init {
		val seconds = get<UserSettingPreferences>(UserSettingPreferences::class.java)[UserSettingPreferences.skipForwardLength] / 1000
		when (seconds) {
			5 -> R.drawable.ic_forward_5
			10 -> R.drawable.ic_forward_10
			30 -> R.drawable.ic_forward_30
			else -> null
		}?.let { setDrawables(arrayOf(ContextCompat.getDrawable(context, it))) }
		setLabels(arrayOf(context.getString(R.string.betts_skip_forward, seconds)))
	}

	override fun onActionClicked(videoPlayerAdapter: VideoPlayerAdapter) =
		videoPlayerAdapter.fastForward()
}
