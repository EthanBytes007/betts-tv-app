package org.jellyfin.androidtv.betts

import android.app.Activity
import android.os.Handler
import android.os.Looper
import kotlin.system.exitProcess

/** Long enough for Android to put the app away and save its settings. */
private const val QUIT_AFTER_MS = 600L

/** Closes the app for real. Leaving it with the home button keeps it in memory, so it wouldn't start from the beginning. */
fun Activity.quit() {
	finishAndRemoveTask()
	Handler(Looper.getMainLooper()).postDelayed({ exitProcess(0) }, QUIT_AFTER_MS)
}
