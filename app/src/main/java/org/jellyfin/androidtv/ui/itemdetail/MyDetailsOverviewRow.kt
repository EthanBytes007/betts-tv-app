package org.jellyfin.androidtv.ui.itemdetail

import androidx.core.util.Consumer
import androidx.core.view.isVisible
import androidx.leanback.widget.Row
import org.jellyfin.androidtv.betts.BettsTracks
import org.jellyfin.androidtv.betts.usualAudio
import org.jellyfin.androidtv.betts.usualSubtitle
import org.jellyfin.androidtv.ui.TextUnderButton
import org.jellyfin.sdk.model.api.BaseItemDto

class MyDetailsOverviewRow @JvmOverloads constructor(
	val item: BaseItemDto,
	var imageDrawable: String? = null,
	var summary: String? = null,
) : Row() {
	private val _actions = mutableListOf<TextUnderButton>()
	val actions get() = _actions.toList()
	val visibleActions get() = _actions.count { it.isVisible }

	/** Another version of the title was picked. */
	var onVersion: Consumer<Int>? = null

	var selectedMediaSourceIndex: Int = 0
		set(value) {
			field = value
			useUsualTracks()
		}
	val source get() = item.mediaSources?.getOrNull(selectedMediaSourceIndex)

	/** What will play. Null when the title has none to choose from. */
	var audioIndex: Int? = null
	var subtitleIndex: Int? = null

	init {
		useUsualTracks()
	}

	private fun useUsualTracks() {
		audioIndex = source?.usualAudio()
		subtitleIndex = source?.usualSubtitle()
	}

	/** After watching, the server knows what was picked in the player. */
	fun followServer(new: BaseItemDto, pick: BettsTracks.Pick?) {
		val same = new.mediaSources?.firstOrNull { it.id == source?.id } ?: return
		// The server can be a moment behind, and what was playing here is certain
		audioIndex = pick?.audio ?: same.usualAudio()
		subtitleIndex = pick?.subtitle ?: same.usualSubtitle()
	}

	fun clearActions() = _actions.clear()
	fun addAction(button: TextUnderButton) = _actions.add(button)
}
