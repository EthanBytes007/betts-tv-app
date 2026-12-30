package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class BettsMeterTests : FunSpec({
	test("Too little says nothing") {
		BettsMeter().megabits shouldBe null
		BettsMeter().apply { add(5, 1000) }.megabits shouldBe null
	}
	test("A steady download") { BettsMeter().apply { for (t in 0L..100L) add(t * 10, 12_500) }.megabits shouldBe 10f }
	test("A slow start doesn't count") {
		BettsMeter().apply { for (t in 0L..100L) add(t * 10, if (t <= 50) 1_000 else 12_500) }.megabits shouldBe 10f
	}
	test("Nor does a burst at the start") {
		BettsMeter().apply { for (t in 0L..100L) add(t * 10, if (t == 0L) 900_000 else 2_500) }.megabits shouldBe 2f
	}
})
