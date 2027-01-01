package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class BettsTrailerTests : FunSpec({
	test("The id is found in every kind of YouTube address") {
		listOf(
			"https://www.youtube.com/watch?v=M7lc1UVf-VE",
			"http://youtube.com/watch?feature=share&v=M7lc1UVf-VE&t=3",
			"https://youtu.be/M7lc1UVf-VE?si=abc",
			"https://www.youtube.com/embed/M7lc1UVf-VE",
			"https://www.youtube-nocookie.com/embed/M7lc1UVf-VE?rel=0",
			"https://m.youtube.com/shorts/M7lc1UVf-VE",
		).map(::youtubeId).toSet() shouldBe setOf("M7lc1UVf-VE")
	}
	test("Anything else has none") {
		listOf("https://vimeo.com/123456789", "https://youtube.com/watch?v=short", "https://youtube.com/watch?v=M7lc1UVf-VEtoolong", "https://evil.com/?u=youtube.com/watch?v=M7lc1UVf-VE", "https://notyoutube.com/watch?v=M7lc1UVf-VE", "")
			.map(::youtubeId).toSet() shouldBe setOf(null)
	}
	test("A place is kept until the TV is turned off") {
		BettsPlace.isSameSitting(asleepThen = 90_000, asleepNow = 90_000, bootsThen = 4, bootsNow = 4) shouldBe true
		BettsPlace.isSameSitting(asleepThen = 90_000, asleepNow = 90_002, bootsThen = 4, bootsNow = 4) shouldBe true
		// Slept in between
		BettsPlace.isSameSitting(asleepThen = 90_000, asleepNow = 700_000, bootsThen = 4, bootsNow = 4) shouldBe false
		// Started again, with or without a count
		BettsPlace.isSameSitting(asleepThen = 0, asleepNow = 0, bootsThen = 4, bootsNow = 5) shouldBe false
		BettsPlace.isSameSitting(asleepThen = 90_000, asleepNow = 0, bootsThen = 0, bootsNow = 0) shouldBe false
	}
})
