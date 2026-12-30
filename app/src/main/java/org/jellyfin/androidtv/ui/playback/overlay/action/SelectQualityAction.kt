package org.jellyfin.androidtv.ui.playback.overlay.action

import android.content.Context
import android.view.Gravity
import android.view.View
import org.jellyfin.androidtv.betts.BettsMenu
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.playback.PlaybackController
import org.jellyfin.androidtv.ui.playback.overlay.CustomPlaybackTransportControlGlue
import org.jellyfin.androidtv.ui.playback.overlay.VideoPlayerAdapter

class SelectQualityAction(
	context: Context,
	customPlaybackTransportControlGlue: CustomPlaybackTransportControlGlue,
) : CustomAction(context, customPlaybackTransportControlGlue) {
	private var popup: BettsMenu? = null

	init {
		initializeWithIcon(R.drawable.ic_select_quality)
	}

	override fun handleClickAction(
		playbackController: PlaybackController,
		videoPlayerAdapter: VideoPlayerAdapter,
		context: Context,
		view: View,
	) {
		videoPlayerAdapter.leanbackOverlayFragment.setFading(false)
		dismissPopup()
		// Only what this file can give, so nothing above its own quality
		val source = playbackController.currentMediaSource.takeUnless { playbackController.isLiveTv }
		val options = playbackController.auto.options(source)
		popup = BettsMenu(context, view, Gravity.END).apply {
			options.forEachIndexed { i, option ->
				menu.add(0, i, i, option.label)
			}

			menu.setGroupCheckable(0, true, true)
			val picked = playbackController.auto.picked(source)
			options.indexOfFirst { it.quality == picked }.takeIf { it >= 0 }?.let { menu.getItem(it).isChecked = true }

			setOnDismissListener {
				videoPlayerAdapter.leanbackOverlayFragment.setFading(true)
				popup = null
			}
			setOnMenuItemClickListener { menuItem ->
				playbackController.changeQuality(options[menuItem.itemId].quality)
				dismiss()
				true
			}
		}
		popup?.show()
	}

	fun dismissPopup() {
		popup?.dismiss()
	}
}
