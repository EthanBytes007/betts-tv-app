package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

class BettsPictureTests : FunSpec({
	fun labels(width: Int, height: Int, megabits: Float?, saved: String = "auto") = BettsPicture(width, height, megabits).options(saved).map { it.label }
	val movie = BettsPicture(1920, 800, 10f)
	val bluray = BettsPicture(3840, 2160, 70f)

	test("Nothing above the file's own quality") {
		labels(3840, 1600, 40f) shouldContainExactly listOf("Auto", "Original (4K)", "1080p", "720p", "480p", "360p")
		labels(1920, 800, 10f) shouldContainExactly listOf("Auto", "Original (1080p)", "720p", "480p", "360p")
		labels(1440, 1080, 10f) shouldContainExactly listOf("Auto", "Original (1080p)", "720p", "480p", "360p")
		labels(1280, 534, 4f) shouldContainExactly listOf("Auto", "Original (720p)", "480p", "360p")
		labels(720, 480, 2f) shouldContainExactly listOf("Auto", "Original (480p)", "360p")
		labels(720, 576, 2f) shouldContainExactly listOf("Auto", "Original (576p)", "360p")
		labels(480, 360, null) shouldContainExactly listOf("Auto", "Original (360p)")
	}
	test("Upright videos from a phone") {
		labels(1080, 1920, 15f) shouldContainExactly listOf("Auto", "Original (1080p)", "720p", "480p", "360p")
		BettsPicture(720, 1280, 5f).quality shouldBe BettsQuality.HD
	}
	test("Sizes in between, and files much heavier than they need to be") {
		labels(2560, 1440, 12f) shouldContainExactly listOf("Auto", "Original (1440p)", "1080p", "720p", "480p", "360p")
		labels(1920, 1080, 32f) shouldContainExactly listOf("Auto", "Original (1080p)", "1080p, less data", "720p", "480p", "360p")
	}
	test("A saved quality above the file means the original") {
		movie.picked("80") shouldBe BettsQuality.ORIGINAL
		movie.picked("20") shouldBe BettsQuality.ORIGINAL
		movie.picked("8") shouldBe BettsQuality.HD
		movie.picked("auto") shouldBe BettsQuality.AUTO
		movie.stream("80").limit shouldBe 200f
		movie.stream("8") shouldBe BettsStream(BettsQuality.HD, 8f)
		// An old, lower number still limits the data
		BettsPicture(1920, 1080, 18f).stream("10") shouldBe BettsStream(BettsQuality.FULL_HD, 10f)
	}
	test("Auto plays the original whenever the connection allows it") {
		movie.best(12f).quality shouldBe BettsQuality.ORIGINAL
		movie.best(11f).quality shouldBe BettsQuality.FULL_HD
		bluray.best(100f).quality shouldBe BettsQuality.ORIGINAL
	}
	test("Auto picks what fits a slower connection, never more than the file") {
		bluray.best(60f).quality shouldBe BettsQuality.UHD
		bluray.best(30f) shouldBe BettsStream(BettsQuality.FULL_HD, 20f)
		bluray.best(6f).quality shouldBe BettsQuality.HD
		movie.best(3f).quality shouldBe BettsQuality.SD
		movie.best(1f).quality shouldBe BettsQuality.LOW
		movie.best(0.1f).megabits shouldBe 0.4f
		BettsPicture(640, 360, 1f).best(0.8f).quality shouldBe BettsQuality.LOW
		for (speed in 1..200) for (picture in listOf(movie, bluray)) {
			val best = picture.best(speed.toFloat())
			(best.megabits <= speed) shouldBe true
			(best.quality == BettsQuality.ORIGINAL || best.quality >= picture.quality) shouldBe true
		}
	}
})
