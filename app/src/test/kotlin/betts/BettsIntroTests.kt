package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.io.File

class BettsIntroTests : FunSpec({
	val file = File("src/main/assets/look/tv/everyday/intro.json").readText()

	test("The animation that comes with the app can be read") {
		val art = BettsIntroArt.read(file)
		art shouldNotBe null
		art?.accent shouldBe 0xFFFF8A00.toInt()
		art?.startSound shouldBe "intro.wav"
	}
	test("A mistake means no animation") {
		BettsIntroArt.read(file.replace("#ff8a00", "orange")) shouldBe null
		BettsIntroArt.read(file.replace("intro.wav", "../secret")) shouldBe null
		BettsIntroArt.read("{}") shouldBe null
		BettsIntroArt.read("nonsense") shouldBe null
	}
})
