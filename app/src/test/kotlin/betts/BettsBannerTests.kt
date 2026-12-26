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
		bettsTag(movie) shouldBe "New movie"
		bettsMeta(movie) shouldBe "2026   PG   1h 41m"

		val episode = BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.EPISODE, name = "Pilot", parentIndexNumber = 1, indexNumber = 2)
		bettsMeta(episode) shouldBe "S1 E2: Pilot"

		bettsTag(BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.SERIES, childCount = 4)) shouldBe "4 new episodes"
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

	test("New Year adds a slide without a title") {
		val a = title(UUID.randomUUID())
		val state = BettsBannerState()
		state.newYear = true
		state.update(listOf(a))
		state.count shouldBe 2
		state.current shouldBe null
		state.move(1)
		state.current shouldBe a
	}
})
