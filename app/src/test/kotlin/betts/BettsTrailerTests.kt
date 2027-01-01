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
	test("A place is kept for an hour") {
		BettsPlace.isRecent(1_000, 61_000) shouldBe true
		BettsPlace.isRecent(1_000, 3_601_000) shouldBe false
		BettsPlace.isRecent(0, 1_798_000_000_000) shouldBe false
		BettsPlace.isRecent(61_000, 1_000) shouldBe false
	}
})
