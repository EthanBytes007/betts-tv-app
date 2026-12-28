package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.util.UUID

class BettsTracksTests : FunSpec({
	val movie = UUID.randomUUID()
	val other = UUID.randomUUID()

	test("A pick is for one title, and lasts until something else starts") {
		val tracks = BettsTracks()
		tracks.choose(movie, 2, -1)
		tracks.forItem(movie) shouldBe null
		tracks.playbackStarts()
		tracks.forItem(movie) shouldBe BettsTracks.Pick(movie, 2, -1)
		tracks.forItem(other) shouldBe null
		tracks.playbackStarts()
		tracks.forItem(movie) shouldBe null
	}
	test("Changes in the player are kept, and only for the same title") {
		val tracks = BettsTracks()
		tracks.choose(movie, 2, -1)
		tracks.playbackStarts()
		tracks.changeAudio(movie, 3)
		tracks.changeSubtitle(other, 5)
		tracks.forItem(movie) shouldBe BettsTracks.Pick(movie, 3, -1)
	}
})
