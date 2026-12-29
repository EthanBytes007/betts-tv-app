package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class BettsCrashReportTests : FunSpec({
	test("Keys are taken out of a crash report") {
		fun clean(text: String) = bettsWithoutKeys(text, "abc123")
		clean("seen abc123 here") shouldBe "seen [hidden] here"
		clean("http://tv/Videos/1/stream?static=true&api_key=77ff&tag=9") shouldBe "http://tv/Videos/1/stream?static=true&api_key=[hidden]&tag=9"
		clean("http://tv/a?ApiKey=77ff") shouldBe "http://tv/a?ApiKey=[hidden]"
		clean("Client=\"Betts.TV\", Token=\"77ff\"") shouldBe "Client=\"Betts.TV\", Token=\"[hidden]\""
		clean("{\"AccessToken\":\"77ff\",\"Name\":\"x\"}") shouldBe "{\"AccessToken\":\"[hidden]\",\"Name\":\"x\"}"
		clean("Authorization: Bearer 0123456789") shouldBe "Authorization: Bearer [hidden]"
	}

	test("The error itself stays readable") {
		val error = "java.lang.IllegalStateException: No item\n\tat tv.betts.Home.load(Home.kt:42)"
		bettsWithoutKeys(error, "") shouldBe error
	}
})
