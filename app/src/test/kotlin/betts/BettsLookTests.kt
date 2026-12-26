package org.jellyfin.androidtv.betts

import androidx.compose.ui.graphics.Color
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate

class BettsLookTests : FunSpec({
	afterTest { BettsSeason.forgetSchedule() }

	test("Colors come from the theme's settings") {
		val palette = paletteFromCss(
			"""
			/* --tv-lamp: #000000; */
			:root { --tv-accent: #fff; --tv-on-accent: #160a0b; /* text */ --tv-bg: #101820; --tv-bg-glow: rgba(1, 2, 3, 0.5); }
			.other { --tv-bg: #202830 }
			"""
		)
		palette.accent shouldBe Color.White
		palette.background shouldBe Color(0xFF202830)
		// A commented-out color and one it can't read keep their built-in values
		palette.lamp shouldBe BettsPalette.THEATRE.lamp
		palette.glow shouldBe BettsPalette.THEATRE.glow
		paletteFromCss("") shouldBe BettsPalette.THEATRE
	}

	test("Published dates replace the built-in ones") {
		BettsSeason.readSchedule(
			"""{"seasons":[{"id":"christmas","on":true,"from":[11,28],"to":[12,26],"greeting":"Merry Christmas"},{"id":"newyear","on":false,"from":[12,31],"to":[1,1]}]}"""
		) shouldBe true
		BettsSeason.on(LocalDate.of(2026, 11, 28)) shouldBe BettsSeason.CHRISTMAS
		BettsSeason.CHRISTMAS.greeting shouldBe "Merry Christmas"
		BettsSeason.on(LocalDate.of(2026, 12, 27)) shouldBe BettsSeason.THEATRE
		BettsSeason.on(LocalDate.of(2026, 12, 31)) shouldBe BettsSeason.THEATRE
	}

	test("A broken file changes nothing") {
		BettsSeason.readSchedule("<html>Not found</html>") shouldBe false
		BettsSeason.readSchedule("""{"seasons":[{"id":"christmas","on":true,"from":[12]}]}""") shouldBe false
		BettsSeason.on(LocalDate.of(2026, 12, 24)) shouldBe BettsSeason.CHRISTMAS
	}
})
