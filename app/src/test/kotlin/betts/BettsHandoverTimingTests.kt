package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.jellyfin.androidtv.betts.BettsHandoverTiming.Step
import org.jellyfin.androidtv.betts.BettsHandoverTiming.place
import org.jellyfin.androidtv.betts.BettsHandoverTiming.step

class BettsHandoverTimingTests : FunSpec({
	test("Paused or stuck, it goes on right there") { place(12_345, 9_000, isMoving = false, converts = true) shouldBe 12_345 }
	test("With plenty loaded it takes a few seconds") {
		place(100_000, 50_000, isMoving = true, converts = false) shouldBe 106_000
		place(100_000, 50_000, isMoving = true, converts = true) shouldBe 108_000
	}
	test("Never after what is loaded, as long as there's something to work with") {
		for (position in 0L..9_000L step 700) for (ahead in 3_100L..60_000L step 900) for (converts in listOf(true, false)) {
			val place = place(position, ahead, true, converts)
			(place - position in 1_500L..ahead - 1_000) shouldBe true
		}
	}
	test("Changes only at the place itself") {
		step(100_000, 106_000, true) shouldBe Step.WAIT
		step(105_970, 106_000, true) shouldBe Step.GO
		step(106_100, 106_000, true) shouldBe Step.GO
		step(109_000, 106_000, true) shouldBe Step.AGAIN
	}
	test("A jump or a pause in between means another place") {
		step(300_000, 106_000, true) shouldBe Step.AGAIN
		step(20_000, 106_000, true) shouldBe Step.AGAIN
		step(103_000, 106_000, false) shouldBe Step.AGAIN
		step(106_000, 106_000, false) shouldBe Step.GO
	}
})
