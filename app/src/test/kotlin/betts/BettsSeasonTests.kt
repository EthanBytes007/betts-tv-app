package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate
import java.time.LocalDateTime

class BettsSeasonTests : FunSpec({
	test("Seasons switch on the right days") {
		BettsSeason.on(LocalDate.of(2026, 11, 30)) shouldBe BettsSeason.THEATRE
		BettsSeason.on(LocalDate.of(2026, 12, 1)) shouldBe BettsSeason.CHRISTMAS
		BettsSeason.on(LocalDate.of(2026, 12, 30)) shouldBe BettsSeason.CHRISTMAS
		BettsSeason.on(LocalDate.of(2026, 12, 31)) shouldBe BettsSeason.NEW_YEAR
		BettsSeason.on(LocalDate.of(2027, 1, 1)) shouldBe BettsSeason.NEW_YEAR
		BettsSeason.on(LocalDate.of(2027, 1, 2)) shouldBe BettsSeason.THEATRE
	}

	test("Countdown reads correctly around midnight") {
		newYearCountdown(LocalDateTime.of(2026, 12, 31, 23, 59, 50)) shouldBe "00m 10s until 2027"
		newYearCountdown(LocalDateTime.of(2026, 12, 31, 20, 30)) shouldBe "3h 30m 00s until 2027"
		newYearCountdown(LocalDateTime.of(2027, 1, 1, 0, 0)) shouldBe "Welcome to 2027"
		newYearCountdown(LocalDateTime.of(2027, 1, 1, 18, 0)) shouldBe "Welcome to 2027"
	}
})
