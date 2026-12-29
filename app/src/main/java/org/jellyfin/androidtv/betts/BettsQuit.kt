package org.jellyfin.androidtv.betts

import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.Lifecycle
import android.app.Activity
import android.os.Handler
import android.os.Looper
import kotlin.system.exitProcess

/** Long enough for Android to put the app away and save its settings. */
private const val QUIT_AFTER_MS = 1_000L

/** Closes the app for real. Leaving it with the home button keeps it in memory, so it wouldn't start from the beginning. */
fun Activity.quit() {
	finishAndRemoveTask()
	Handler(Looper.getMainLooper()).postDelayed({
		// Unless someone already opened it again
		if (!ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) exitProcess(0)
	}, QUIT_AFTER_MS)
}
