package org.jellyfin.androidtv.betts

import android.os.SystemClock
import android.view.KeyEvent
import androidx.leanback.widget.BaseGridView

/** How long the top row holds on after someone moved up to it. */
private const val HOLD_MS = 600L

/**
 * Up always goes to the row above, so the selection can't slip away to a button at the top of the
 * screen while the page scrolls. Holding Up, or pressing it quickly, stops at the top row. From
 * there, one more press goes to the buttons above.
 */
fun BaseGridView.stepUpRowByRow(columns: Int = 1) {
	var movedAt = 0L
	setOnKeyInterceptListener { event ->
		if (event.keyCode != KeyEvent.KEYCODE_DPAD_UP || event.action != KeyEvent.ACTION_DOWN || selectedPosition < 0) {
			return@setOnKeyInterceptListener false
		}

		val above = selectedPosition - columns
		val now = SystemClock.uptimeMillis()
		when {
			above >= 0 -> {
				movedAt = now
				setSelectedPositionSmooth(above)
				true
			}

			event.repeatCount > 0 || now - movedAt < HOLD_MS -> {
				movedAt = now
				true
			}

			else -> false
		}
	}
}
