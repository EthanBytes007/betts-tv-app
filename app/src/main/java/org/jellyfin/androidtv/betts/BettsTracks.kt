package org.jellyfin.androidtv.betts

import java.util.UUID

/**
 * The audio and subtitles picked on a title's page. The player uses them for that title only, also
 * when it has to start the video again. A subtitle of -1 means off.
 */
class BettsTracks {
	data class Pick(val item: UUID, val audio: Int?, val subtitle: Int?)

	private var next: Pick? = null
	private var current: Pick? = null

	/** What the page shows, right before it starts the title. */
	fun choose(item: UUID, audio: Int?, subtitle: Int?) {
		next = Pick(item, audio, subtitle)
	}

	/** Every way of starting something ends up here, so an older pick is never left behind. */
	fun playbackStarts() {
		current = next
		next = null
	}

	fun forItem(item: UUID?): Pick? = current?.takeIf { it.item == item }

	/** Changed in the player. */
	fun changeAudio(item: UUID?, index: Int) {
		current = forItem(item)?.copy(audio = index) ?: current
	}

	fun changeSubtitle(item: UUID?, index: Int) {
		current = forItem(item)?.copy(subtitle = index) ?: current
	}
}
