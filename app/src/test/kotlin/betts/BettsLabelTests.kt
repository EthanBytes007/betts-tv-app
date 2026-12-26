package org.jellyfin.androidtv.betts

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

class BettsLabelTests : FunSpec({
	test("Labels match the examples shared with the website") {
		val settings = Json.parseToJsonElement(File("src/main/assets/look/settings.json").readText()).jsonObject
		val labels = BettsLabels.read(settings.getValue("label").jsonObject)

		// A copy of tests/labels.json in the betts-tv-theme repository
		val examples = Json.parseToJsonElement(File("src/test/resources/betts/labels.json").readText()).jsonArray
		examples.map { it.jsonObject }.forEach { example ->
			withClue(example.toString()) {
				labels.labelFor(
					library = example.getValue("library").jsonPrimitive.content,
					isMovie = example.getValue("type").jsonPrimitive.content == "Movie",
					count = example["count"]?.jsonPrimitive?.int ?: 1,
				) shouldBe example.getValue("label").jsonPrimitive.content
			}
		}
	}
})
