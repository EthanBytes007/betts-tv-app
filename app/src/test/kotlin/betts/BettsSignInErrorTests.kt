package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.string.shouldContain
import org.jellyfin.androidtv.auth.model.ApiClientErrorLoginState
import org.jellyfin.androidtv.auth.model.ServerUnavailableState
import org.jellyfin.sdk.api.client.exception.InvalidContentException
import org.jellyfin.sdk.api.client.exception.InvalidStatusException

class BettsSignInErrorTests : FunSpec({
	test("Each sign-in problem gets its own message") {
		signInErrorMessage(ApiClientErrorLoginState(InvalidStatusException(401)), null) shouldContain "Wrong username or password"
		signInErrorMessage(ApiClientErrorLoginState(InvalidStatusException(500)), null) shouldContain "error 500"
		signInErrorMessage(ApiClientErrorLoginState(InvalidContentException("test")), null) shouldContain "couldn't read the reply"
		signInErrorMessage(ServerUnavailableState, null) shouldContain "Couldn't reach"
	}
})
