package org.jellyfin.androidtv.betts

import androidx.compose.ui.graphics.Color
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import java.io.File
import java.io.InputStream
import java.time.LocalDate
import java.time.LocalDateTime

private class MemoryFiles(private val files: Map<String, String>) : BettsFiles {
	override val version = "test"
	override fun open(path: String): InputStream? = files[path]?.byteInputStream()
}

class BettsLookTests : FunSpec({
	val halloween = mapOf(
		"seasons.json" to """{"seasons":[{"id":"halloween","on":true,"from":[10,1],"to":[10,31],"greeting":"Boo"},{"id":"web-only","on":true,"from":[7,4],"to":[7,4]}]}""",
		"settings.json" to """{"name":"Betts.TV","server":" https://tv.example.com ","banner":{"titles":5,"seconds":12}}""",
		"tv/everyday/look.json" to """{"colors":{"accent":"#fff8ec"}}""",
		"seasons/halloween/tv/look.json" to """{"name":"Spooky season","colors":{"bg":"#120a1c"},"logo":"logo.webp","home-logo":"small.webp","signin":[
			{"type":"gradient","stops":[[0,"#000"],[1,"#331144"]]},
			{"type":"fall","src":"leaf.webp","count":20,"spin":true,"speed":[30,60]},
			{"type":"hologram","power":9000}]}""",
		"seasons/halloween/tv/logo.webp" to "x",
		"seasons/halloween/tv/small.webp" to "x",
		"seasons/halloween/tv/leaf.webp" to "x",
	)

	test("A new holiday needs nothing but files") {
		val catalog = BettsCatalog.read(MemoryFiles(halloween))
		catalog.on(LocalDate.of(2027, 9, 30)).id shouldBe BettsCatalog.EVERYDAY
		val look = catalog.on(LocalDate.of(2027, 10, 31))
		look.id shouldBe "halloween"
		look.greeting shouldBe "Boo"
		catalog.settings.server shouldBe "https://tv.example.com"
		look.homeLogo shouldBe "small.webp"
		catalog.everyday.homeLogo shouldBe null
		look.colors.background shouldBe Color(0xFF120A1C)
		// A piece this version doesn't know is skipped
		look.signIn shouldHaveSize 2
		// One without a TV look is left out
		catalog.seasons shouldHaveSize 1
		catalog.seasons.single().name shouldBe "Spooky season"
		catalog.everyday.name shouldBe "Everyday"
		catalog.settings.bannerTitles shouldBe 5
	}

	test("Mistakes are caught before a look is used") {
		listOf(
			halloween - "seasons/halloween/tv/leaf.webp",
			halloween - "tv/everyday/look.json",
			halloween + ("seasons.json" to "<html>Not found</html>"),
			halloween + ("seasons.json" to """{"seasons":[{"id":"halloween","from":[13,1],"to":[10,31]}]}"""),
			halloween + ("seasons.json" to """{"seasons":[{"id":"../../secrets","from":[10,1],"to":[10,31]}]}"""),
			halloween + ("seasons/halloween/tv/look.json" to """{"colors":{},"signin":[{"type":"gradient","stops":[[0,"red"],[1,"#fff"]]}]}"""),
			halloween + ("seasons/halloween/tv/look.json" to """{"logo":"../../../secret.png"}"""),
		).forEach { files -> shouldThrow<IllegalArgumentException> { BettsCatalog.read(MemoryFiles(files)) } }
	}

	test("The look that comes with the app is complete") {
		val folder = listOf(File("src/main/assets/look"), File("app/src/main/assets/look")).first { it.isDirectory }
		val catalog = BettsCatalog.read(FolderFiles(folder, "bundled"))
		catalog.on(LocalDate.of(2026, 11, 30)).id shouldBe BettsCatalog.EVERYDAY
		catalog.on(LocalDate.of(2026, 12, 1)).id shouldBe "christmas"
		catalog.on(LocalDate.of(2026, 12, 30)).id shouldBe "christmas"
		catalog.on(LocalDate.of(2026, 12, 31)).id shouldBe "newyear"
		catalog.on(LocalDate.of(2027, 1, 1)).id shouldBe "newyear"
		catalog.on(LocalDate.of(2027, 1, 2)).id shouldBe BettsCatalog.EVERYDAY
		catalog.everyday.signIn shouldHaveSize 4
	}

	test("Server colors come from the theme's settings") {
		val colors = cssColors("/* --tv-lamp: #000000; */ :root { --tv-accent: #fff; --tv-bg: #101820; --tv-bg-glow: rgba(1, 2, 3, 0.5) } .x { --tv-bg: #202830 }")
		colors shouldBe mapOf("accent" to "#fff", "bg" to "#202830")
		BettsPalette.PLAIN.with(colors).background shouldBe Color(0xFF202830)
	}

	test("Checksums match the ones GitHub gives") {
		BettsGitHub.gitChecksum("hello\n".toByteArray()) shouldBe "ce013625030ba8dba906f756967f9e9ca394464a"
	}

	test("Countdown reads correctly around midnight") {
		newYearCountdown(LocalDateTime.of(2026, 12, 31, 23, 59, 50)) shouldBe "00m 10s until 2027"
		newYearCountdown(LocalDateTime.of(2026, 12, 31, 20, 30)) shouldBe "3h 30m 00s until 2027"
		newYearCountdown(LocalDateTime.of(2027, 1, 1, 0, 0)) shouldBe "Welcome to 2027"
	}

	test("Update information is read, and can't point somewhere else") {
		val address = "https://example.com/releases/version.json"
		val good = """{"versionCode":1010099,"version":"1.1.0","notes":"New","apk":"betts-tv.apk","sha256":"ABC","size":5}"""
		readUpdate(good, address)?.apkUrl shouldBe "https://example.com/releases/betts-tv.apk"
		readUpdate(good.replace("betts-tv.apk", "https://elsewhere.com/x.apk"), address) shouldBe null
		readUpdate("Not found", address) shouldBe null
	}
})
