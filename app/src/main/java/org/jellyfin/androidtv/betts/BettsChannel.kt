package org.jellyfin.androidtv.betts

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import org.jellyfin.androidtv.BuildConfig

/** Whether this TV gets new versions and looks early. Off unless an administrator turns it on. */
object BettsChannel {
	private const val KEY_BETA = "beta"
	private lateinit var store: SharedPreferences

	var beta by mutableStateOf(false)
		private set

	/** The branch of betts-tv-theme this TV gets its looks from. */
	val branch get() = if (beta) "beta" else "main"

	val installed = BettsVersion.read(BuildConfig.VERSION_NAME)

	fun restore(context: Context) {
		store = context.getSharedPreferences("betts_channel", Context.MODE_PRIVATE)
		beta = store.getBoolean(KEY_BETA, false)
	}

	fun change(beta: Boolean) {
		this.beta = beta
		store.edit { putBoolean(KEY_BETA, beta) }
	}
}

/** A version by its name, such as 1.2.0-beta.3. A finished version comes after all of its betas. */
data class BettsVersion(val major: Int, val minor: Int, val patch: Int, val early: Int?, val isBeta: Boolean) : Comparable<BettsVersion> {
	override fun compareTo(other: BettsVersion) =
		compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch }, { it.early ?: Int.MAX_VALUE })

	companion object {
		fun read(name: String): BettsVersion {
			val numbers = name.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
			val early = name.substringAfter('-', "").takeIf { it.isNotEmpty() }
			return BettsVersion(
				major = numbers.getOrElse(0) { 0 },
				minor = numbers.getOrElse(1) { 0 },
				patch = numbers.getOrElse(2) { 0 },
				early = early?.let { it.substringAfter('.', "").toIntOrNull() ?: 0 },
				isBeta = early?.startsWith("beta") == true,
			)
		}
	}
}

/**
 * The version this TV should move to, or null to stay. Android only goes up in [BettsUpdate.versionCode],
 * so each beta is published together with the normal version under a higher code, which is the [wayBack].
 */
@Suppress("LongParameterList")
fun chooseUpdate(installed: BettsVersion, code: Int, wantsBeta: Boolean, normal: BettsUpdate?, beta: BettsUpdate?, wayBack: BettsUpdate?): BettsUpdate? {
	fun BettsUpdate.name() = BettsVersion.read(version)
	return when {
		// By name too, so a small fix for everyone doesn't take a newer beta away
		wantsBeta -> listOfNotNull(normal, beta).filter { it.versionCode > code && it.name() > installed }.maxByOrNull { it.name() }
		normal != null && normal.versionCode > code -> normal
		installed.isBeta -> wayBack?.takeIf { it.versionCode > code }
		else -> null
	}
}
