package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class BettsAutoWatchTests : FunSpec({
	/** Plays second by second and gives the second at which it's too slow, if any. */
	fun BettsAutoWatch.run(from: Int, to: Int, converts: Boolean = false, left: Long = 3_600_000, stalled: (Int) -> Boolean = { false }, ahead: (Int) -> Long) =
		(from..to).firstOrNull { isSlow(it * 1000L, stalled(it), ahead(it), left, converts) }
	fun watch() = BettsAutoWatch().apply { starts(0) }

	test("Video that loads well stays as it is") { watch().run(1, 600) { minOf(50_000L, it * 3_000L) } shouldBe null }
	test("A buffer that swings but is refilled is fine") { watch().run(1, 600) { 25_000L + (it % 30) * 800L } shouldBe null }
	test("Running out is seen before the video stops") {
		val at = watch().run(1, 120) { 50_000L - it * 700L }!!
		(50_000L - at * 700L in 15_000L..20_000L) shouldBe true
	}
	test("The end of a title isn't running out") { watch().run(1, 60, left = 5_000) { 20_000L - it * 300L } shouldBe null }
	test("A stop in the middle counts after a few seconds") { watch().run(1, 60, stalled = { it >= 30 }) { 0 } shouldBe 34 }
	test("Two short stops in a minute count") { watch().run(1, 90, stalled = { it == 30 || it == 50 }) { 9_000 } shouldBe 50 }
	test("Loading after a jump doesn't count, unless it never ends") {
		watch().apply { jumped(30_000) }.run(31, 38, stalled = { it < 36 }) { 0 } shouldBe null
		watch().run(1, 60, stalled = { true }) { 0 } shouldBe 17
		watch().run(1, 60, converts = true, stalled = { it < 8 }) { 9_000 } shouldBe null
	}
	test("How fast a title comes in") {
		val watch = watch()
		watch.loadRate() shouldBe null
		for (t in 1..30) watch.loadedTo(t * 1000L, 50_000L + t * 375L)
		watch.loadRate() shouldBe 0.375f
		watch.jumped(31_000)
		watch.loadedTo(32_000, 900_000)
		watch.loadRate() shouldBe null
	}
	test("After two drops it stays where it is for the rest of the title") {
		val watch = watch()
		watch.wentDown(100_000)
		watch.mayRise(1_000_000, 40_000) shouldBe true
		watch.wentDown(1_100_000)
		(1_100L..9_000L step 10).any { watch.mayRise(it * 1000, 50_000) } shouldBe false
	}
	test("When the connection isn't good enough to go up, it's tried less and less often") {
		val watch = watch()
		val tries = (1..3_600).filter { second ->
			watch.mayRise(second * 1000L, 40_000).also { if (it) watch.foundNothing(second * 1000L) }
		}
		tries.take(5) shouldBe listOf(45, 135, 315, 675, 1_035)
		watch.starts(3_600_000)
		watch.mayRise(3_960_000, 40_000) shouldBe true
	}
	test("Going up is tried now and then, and less often after going down") {
		val watch = watch()
		watch.mayRise(40_000, 40_000) shouldBe false
		watch.mayRise(45_000, 5_000) shouldBe false
		watch.mayRise(45_000, 40_000) shouldBe true
		watch.mayRise(60_000, 40_000) shouldBe false
		watch.wentDown(200_000)
		watch.starts(201_000)
		watch.mayRise(280_000, 40_000) shouldBe false
		watch.mayRise(291_000, 40_000) shouldBe true
	}
})
