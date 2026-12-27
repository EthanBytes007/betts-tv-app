package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import java.util.UUID

class BettsBannerTests : FunSpec({
	fun title(id: UUID) = BettsTitle(id, "Title", "New movie", "", null, "http://server/backdrop", null, playable = true, started = false)

	test("Titles are described correctly") {
		val movie = BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.MOVIE, productionYear = 2026, officialRating = "PG", runTimeTicks = 60_600_000_000)
		bettsMeta(movie) shouldBe "2026   PG   1h 41m"

		val episode = BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.EPISODE, name = "Pilot", parentIndexNumber = 1, indexNumber = 2)
		bettsMeta(episode) shouldBe "S1 E2: Pilot"
	}

	test("The banner wraps around and keeps its place when refreshed") {
		val (a, b, c) = List(3) { title(UUID.randomUUID()) }
		val state = BettsBannerState()
		state.move(1)
		state.update(listOf(a, b))
		state.move(-1)
		state.current shouldBe b
		state.update(listOf(c, a, b))
		state.current shouldBe b
		state.move(1)
		state.current shouldBe c
	}

	test("A look can add a slide of its own") {
		val a = title(UUID.randomUUID())
		val state = BettsBannerState()
		state.showExtraSlide(true)
		state.update(listOf(a))
		state.count shouldBe 2
		state.current shouldBe null
		state.upcoming shouldBe a
		state.move(1)
		state.current shouldBe a
		state.upcoming shouldBe null

		// It stays on the same title when the slide goes away
		state.showExtraSlide(false)
		state.current shouldBe a
	}

	test("Play becomes Resume without changing the title on show") {
		val (a, b) = List(2) { title(UUID.randomUUID()) }
		val state = BettsBannerState()
		state.update(listOf(a, b))
		state.move(1)
		state.update(listOf(a, b.copy(started = true)))
		state.current shouldBe b.copy(started = true)
		state.upcoming shouldBe a
	}
})
