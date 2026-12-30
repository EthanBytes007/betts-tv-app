package org.jellyfin.androidtv.betts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit
import org.jellyfin.androidtv.ui.startup.StartupActivity
import timber.log.Timber

/**
 * Opens the app again after it updated itself. Android closes it for that, and since version 10 only lets
 * an app that may display over others come back on its own, so people are asked for that once.
 */
class BettsReopen(private val context: Context) {
	private val store = context.getSharedPreferences("betts_reopen", Context.MODE_PRIVATE)

	val allowed get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || Settings.canDrawOverlays(context)

	/** Whether the question still has to be asked. */
	val shouldAsk get() = !allowed && !store.getBoolean(KEY_ASKED, false)

	fun asked() = store.edit { putBoolean(KEY_ASKED, true) }

	fun openSetting() = listOf(
		Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
		Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
	).any { intent -> runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }

	/** An update is about to close the app. Saved right away, because Android doesn't wait. */
	fun expect() = store.edit(commit = true) { putLong(KEY_EXPECTED, System.currentTimeMillis()) }

	fun cancel() = store.edit { remove(KEY_EXPECTED) }

	/** Only after an update that was started here, and not one from a computer or a store. */
	fun reopen() {
		val since = System.currentTimeMillis() - store.getLong(KEY_EXPECTED, 0L)
		cancel()
		if (since !in 0 until EXPECTED_MS || !allowed) return
		Timber.i("Opening again after an update")
		runCatching { context.startActivity(Intent(context, StartupActivity::class.java).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
			.onFailure { Timber.w(it, "Unable to open again") }
	}

	class Receiver : BroadcastReceiver() {
		override fun onReceive(context: Context, intent: Intent) {
			if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) BettsReopen(context).reopen()
		}
	}

	private companion object {
		const val KEY_ASKED = "asked"
		const val KEY_EXPECTED = "expected"
		const val EXPECTED_MS = 900_000L
	}
}
