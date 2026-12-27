package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class BettsBetaTests : FunSpec({
	fun update(version: String, code: Int) = BettsUpdate(code, version, null, "", "", 1)
	fun choose(installed: String, code: Int, wantsBeta: Boolean, normal: BettsUpdate?, beta: BettsUpdate? = null, wayBack: BettsUpdate? = null) =
		chooseUpdate(BettsVersion.read(installed), code, wantsBeta, normal, beta, wayBack)?.let { it.version to it.versionCode }

	val normal = update("1.1.2", 10)
	val beta = update("1.2.0-beta.1", 12)
	val wayBack = update("1.1.2", 13)

	test("A finished version comes after its betas") {
		listOf("1.2.0", "1.2.0-beta.10", "1.1.9", "1.2.0-beta.2", "1.3.0-beta.1").sortedBy(BettsVersion::read) shouldBe
			listOf("1.1.9", "1.2.0-beta.2", "1.2.0-beta.10", "1.2.0", "1.3.0-beta.1")
	}
	test("Betas are only for TVs that asked for them") {
		choose("1.1.2", 10, false, normal, beta, wayBack) shouldBe null
		choose("1.1.2", 10, true, normal, beta, wayBack) shouldBe ("1.2.0-beta.1" to 12)
	}
	test("A TV can leave the beta") {
		choose("1.2.0-beta.1", 12, false, normal, beta, wayBack) shouldBe ("1.1.2" to 13)
		choose("1.1.2", 13, false, normal, beta, wayBack) shouldBe null
	}
	test("Everyone gets the finished version, wherever they are") {
		val finished = update("1.2.0", 14)
		choose("1.1.2", 10, false, finished) shouldBe ("1.2.0" to 14)
		choose("1.1.2", 13, false, finished) shouldBe ("1.2.0" to 14)
		choose("1.2.0-beta.1", 12, true, finished, beta, wayBack) shouldBe ("1.2.0" to 14)
		choose("1.2.0-beta.1", 12, false, finished, beta, wayBack) shouldBe ("1.2.0" to 14)
		choose("1.2.0", 14, true, finished, beta, wayBack) shouldBe null
	}
	test("A small fix doesn't take a newer beta away, but is the way back from it") {
		val fix = update("1.1.3", 14)
		choose("1.2.0-beta.1", 12, true, fix, beta, wayBack) shouldBe null
		choose("1.2.0-beta.1", 12, false, fix, beta, wayBack) shouldBe ("1.1.3" to 14)
		choose("1.1.2", 13, false, fix, beta, wayBack) shouldBe ("1.1.3" to 14)
	}
	test("Offline never moves a TV") {
		choose("1.2.0-beta.1", 12, false, null) shouldBe null
		choose("1.2.0-beta.1", 12, true, null) shouldBe null
	}
	test("beta.json names releases, never addresses") {
		fun file(tag: String, apk: String) = """{"beta":{"tag":"$tag","versionCode":12,"version":"1.2.0-beta.1","apk":"$apk","size":5,"sha256":"AB"}}"""
		readBeta(file("v1.2.0-beta.1", "betts-tv.apk"), "https://x/download/")?.beta?.apkUrl shouldBe "https://x/download/v1.2.0-beta.1/betts-tv.apk"
		readBeta(file("v1/../../evil", "betts-tv.apk"), "https://x/") shouldBe null
		readBeta(file("v1", "../a.apk"), "https://x/")?.beta shouldBe null
		readBeta("{}", "https://x/")?.beta shouldBe null
		readBeta("nonsense", "https://x/") shouldBe null
	}
})
