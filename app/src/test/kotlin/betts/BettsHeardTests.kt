package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class BettsHeardTests : FunSpec({
	val titles = listOf(
		"Spider-Man: Far from Home", "WALL·E", "The Long Harbor", "Rocky II", "Rocky", "Amélie", "Ocean's Eleven", "Fast & Furious",
		"Play Misty for Me", "Up", "Copper Sky", "Night Ferry", "M*A*S*H", "Schindler's List", "Harry Potter and the Goblet of Fire", "Harry Potter and the Chamber of Secrets",
	)
	fun heard(vararg guesses: String) = BettsHeard.best(guesses.toList(), titles)

	test("Titles are searched for the way the library writes them") {
		heard("spider man far from home") shouldBe "Spider-Man: Far from Home"
		heard("spider man") shouldBe "Spider-Man"
		heard("wall e") shouldBe "WALL·E"
		heard("rocky 2") shouldBe "Rocky II"
		heard("rocky two") shouldBe "Rocky II"
		heard("amelie") shouldBe "Amélie"
		heard("oceans 11") shouldBe "Ocean's Eleven"
		heard("fast and furious") shouldBe "Fast & Furious"
	}
	test("A small mistake still finds the title") {
		heard("the long harbour") shouldBe "The Long Harbor"
		heard("night fairy") shouldBe "Night Ferry"
		heard("shindlers list") shouldBe "Schindler's List"
	}
	test("Another guess wins when only that one is in the library") { heard("copper ski", "copper sky") shouldBe "Copper Sky" }
	test("Asking in a sentence works, also for a title that sounds like one") {
		heard("search for copper sky") shouldBe "Copper Sky"
		heard("Play rocky please") shouldBe "Rocky"
		heard("find me up") shouldBe "Up"
		heard("play misty for me") shouldBe "Play Misty for Me"
	}
	test("Part of several titles stays that part") { heard("harry potter") shouldBe "Harry Potter" }
	test("Someone or something else is left alone") {
		heard("tom hanks") shouldBe "tom hanks"
		heard("search for tom hanks", "tom banks") shouldBe "tom hanks"
		heard("rock") shouldBe "rock"
		heard("cooper") shouldBe "cooper"
		BettsHeard.best(listOf("anything"), emptyList()) shouldBe "anything"
		BettsHeard.best(emptyList(), titles) shouldBe ""
	}
})
