package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class BettsNotesTests : FunSpec({
	test("Headings and their changes") {
		readNotes("New\n• Voice search\n• Icons\n\nFixed\n•  Audio ") shouldBe listOf(BettsNotes("New", listOf("Voice search", "Icons")), BettsNotes("Fixed", listOf("Audio")))
	}
	test("Notes of older versions") {
		readNotes("The startup sound is half as loud.") shouldBe listOf(BettsNotes(null, listOf("The startup sound is half as loud.")))
		readNotes("• One\n• Two") shouldBe listOf(BettsNotes(null, listOf("One", "Two")))
	}
	test("No notes") { listOf(null, "", " \n ").forEach { readNotes(it) shouldBe emptyList() } }
})
