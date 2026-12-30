package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe

class BettsQualityTests : FunSpec({
	test("What is picked is what is shown as picked") {
		BettsQuality.entries.forEach {
			BettsQuality.of(it.megabits) shouldBe it
			if (it != BettsQuality.AUTO) BettsQuality.megabits(it.megabits) shouldBe it.megabits.toFloat()
		}
	}
	test("Every number from the old list has a place") {
		mapOf(
			"200" to "Original", "120" to "Original", "100" to "Original", "90" to "4K", "30" to "4K", "20" to "1080p",
			"10" to "1080p", "5" to "720p", "3" to "480p", "2" to "480p", "1" to "360p", "0.42" to "360p",
		).forEach { (saved, label) -> BettsQuality.of(saved).label shouldBe label }
	}
	test("A slow connection from the old list doesn't get more data than before") {
		BettsQuality.megabits("10") shouldBe 10f
		BettsQuality.megabits("0.42") shouldBeLessThan 1f
	}
	test("Something unreadable plays in the original quality") {
		listOf(null, "", "0", "fast").forEach { BettsQuality.of(it) shouldBe BettsQuality.ORIGINAL; BettsQuality.megabits(it) shouldBe 200f }
	}
})
