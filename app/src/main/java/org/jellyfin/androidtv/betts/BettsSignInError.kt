package org.jellyfin.androidtv.betts

import org.jellyfin.androidtv.auth.model.ApiClientErrorLoginState
import org.jellyfin.androidtv.auth.model.LoginState
import org.jellyfin.androidtv.auth.model.Server
import org.jellyfin.sdk.api.client.exception.InvalidContentException
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.exception.SecureConnectionException

/**
 * Says why signing in failed. The original app shows "Unable to connect to server" for all of
 * these, even when the server answered and turned the sign-in down.
 */
@Suppress("MagicNumber")
fun signInErrorMessage(state: LoginState, server: Server?): String {
	val error = (state as? ApiClientErrorLoginState)?.error
	val version = server?.version ?: "unknown"

	return when {
		error is InvalidStatusException && error.status == 401 ->
			"Wrong username or password. Check capital letters and try again."

		error is InvalidStatusException && error.status == 403 ->
			"The server blocked this sign-in (403). The account may be disabled or not allowed on this network."

		error is InvalidStatusException ->
			"The server had a problem signing you in (error ${error.status}, Jellyfin $version). Check the server log."

		error is InvalidContentException ->
			"The server answered, but this app couldn't read the reply. It may not work with Jellyfin $version yet."

		error is SecureConnectionException ->
			"Couldn't make a secure connection to ${server?.address}. Check the server's certificate."

		else -> "Couldn't reach ${server?.address ?: "the server"}. Check that it's on and that the TV is on the same network."
	}
}
