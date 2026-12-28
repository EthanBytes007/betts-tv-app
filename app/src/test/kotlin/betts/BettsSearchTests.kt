package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import java.util.UUID

class BettsSearchTests : FunSpec({
	fun item() = BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.MOVIE)

	test("Recent searches start with the newest and have each one once") {
		withSearch(emptyList(), " heat ") shouldBe listOf("heat")
		withSearch(listOf("up", "heat"), "Heat") shouldBe listOf("Heat", "up")
		withSearch(listOf("up"), "  ") shouldBe listOf("up")
		withSearch(listOf("1", "2", "3", "4", "5", "6"), "7") shouldBe listOf("7", "1", "2", "3", "4", "5")
	}

	test("The selection goes back to the opened card, or to the first one") {
		val (first, second) = item() to item()
		val rows = listOf(BettsRow("Movies", listOf(first)), BettsRow("Shows", listOf(first, second)))
		cardToSelect(rows, "Shows/${second.id}") shouldBe (1 to "Shows/${second.id}")
		cardToSelect(rows, "Shows/gone") shouldBe (0 to "Movies/${first.id}")
		cardToSelect(rows, null) shouldBe (0 to "Movies/${first.id}")
		cardToSelect(emptyList(), null) shouldBe null
	}
})
