package org.jellyfin.androidtv.betts

private const val HIDDEN = "[hidden]"

/** Names that come before a secret, in addresses, headers and JSON. */
private val KEYS = Regex("""(?i)\b(api_?key|access_?token|x-(?:emby|mediabrowser)-token|token|password|pw|secret)("?\s*[=:]\s*"?)[^\s"&,;)}\]]+""")
private val BEARER = Regex("""(?i)\b(bearer|basic)\s+[\w.~+/=-]{8,}""")

/** A crash report that can be passed on: nothing in it lets someone sign in. */
fun bettsWithoutKeys(report: String, token: String): String = report
	.let { if (token.isBlank()) it else it.replace(token, HIDDEN) }
	.replace(KEYS) { "${it.groupValues[1]}${it.groupValues[2]}$HIDDEN" }
	.replace(BEARER) { "${it.groupValues[1]} $HIDDEN" }
