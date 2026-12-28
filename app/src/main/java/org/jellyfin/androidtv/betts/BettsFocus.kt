package org.jellyfin.androidtv.betts

import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import androidx.leanback.widget.BaseGridView
import androidx.leanback.widget.HorizontalGridView

/** How long the top row holds on after someone moved up to it. */
private const val HOLD_MS = 600L

/**
 * Keeps the selection on the page while someone moves around it, so it can't slip away to a button
 * at the top of the screen. Up always goes to the row above. Holding it, or pressing it quickly,
 * stops at the top row, and from there one more press goes to the buttons above.
 */
fun BaseGridView.keepSelectionInside(columns: Int = 1) {
	var movedAt = 0L
	setOnKeyInterceptListener { event ->
		if (event.action != KeyEvent.ACTION_DOWN || selectedPosition < 0) return@setOnKeyInterceptListener false

		when (event.keyCode) {
			KeyEvent.KEYCODE_DPAD_UP -> {
				val above = selectedPosition - columns
				val now = SystemClock.uptimeMillis()
				val stay = above >= 0 || event.repeatCount > 0 || now - movedAt < HOLD_MS
				if (above >= 0) setSelectedPositionSmooth(above)
				if (stay) movedAt = now
				stay
			}

			KeyEvent.KEYCODE_DPAD_DOWN -> moveInside(View.FOCUS_DOWN)
			KeyEvent.KEYCODE_DPAD_LEFT -> moveInside(View.FOCUS_LEFT) { BettsDrawer.openFromEdge() }
			KeyEvent.KEYCODE_DPAD_RIGHT -> moveInside(View.FOCUS_RIGHT)
			else -> false
		}
	}
}

/** For a list that moves the selection by itself: Left on the first card opens the menu. */
fun BaseGridView.openMenuFromEdge() = setOnKeyInterceptListener { event ->
	val focused = findFocus()?.takeIf { it != this }
	if (event.action != KeyEvent.ACTION_DOWN || event.keyCode != KeyEvent.KEYCODE_DPAD_LEFT || focused == null) return@setOnKeyInterceptListener false
	focused.isLeftmost(focused.focusSearch(View.FOCUS_LEFT)).also { if (it) BettsDrawer.openFromEdge() }
}

/** Moves the selection as usual, unless it would leave this list. */
private fun BaseGridView.moveInside(direction: Int, onEdge: () -> Unit = {}): Boolean {
	val focused = findFocus()?.takeIf { it != this } ?: return false
	val next = focused.focusSearch(direction)
	val atEdge = direction == View.FOCUS_LEFT && focused.isLeftmost(next)
	if (next != null && next != focused && !atEdge && generateSequence(next.parent) { it.parent }.any { it === this }) {
		next.requestFocus(direction)
	} else {
		onEdge()
	}
	return true
}

/** Whether there is nothing further to the left. In that case Android can still answer with the row around it, or with something below. */
private fun View.isLeftmost(next: View?): Boolean {
	val row = generateSequence(parent) { it.parent }.firstOrNull { it is HorizontalGridView } as HorizontalGridView?
	return if (row != null) row.selectedPosition <= 0 else next == null || next.leftOnScreen() >= leftOnScreen()
}

private fun View.leftOnScreen() = IntArray(2).also(::getLocationOnScreen)[0]
