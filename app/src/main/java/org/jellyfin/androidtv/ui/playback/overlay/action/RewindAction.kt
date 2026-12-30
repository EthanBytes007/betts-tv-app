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
class RewindAction(context: Context) : PlaybackControlsRow.RewindAction(context), AndroidAction {
	init {
		val seconds = get<UserSettingPreferences>(UserSettingPreferences::class.java)[UserSettingPreferences.skipBackLength] / 1000
		when (seconds) {
			5 -> R.drawable.ic_replay_5
			10 -> R.drawable.ic_replay_10
			30 -> R.drawable.ic_replay_30
			else -> null
		}?.let { setDrawables(arrayOf(ContextCompat.getDrawable(context, it))) }
		setLabels(arrayOf(context.getString(R.string.betts_skip_back, seconds)))
	}

	override fun onActionClicked(videoPlayerAdapter: VideoPlayerAdapter) =
		videoPlayerAdapter.rewind()
}
