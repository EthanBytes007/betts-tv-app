package org.jellyfin.androidtv.betts

import android.app.SearchManager
import android.content.Intent
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Searching by voice from outside the search page's own microphone button. */
object BettsVoice {
	private const val ASSISTANT_SEARCH = "com.google.android.gms.actions.SEARCH_ACTION"

	/** Someone pressed a voice button, and the search page should listen as soon as it can. */
	var asked by mutableStateOf(false)

	/** The remote's voice button, on TVs that let apps have it. Most Google TVs keep it for the assistant. */
	fun isVoiceKey(keyCode: Int) = keyCode == KeyEvent.KEYCODE_SEARCH || keyCode == KeyEvent.KEYCODE_VOICE_ASSIST

	fun isSearch(action: String?) = action == Intent.ACTION_SEARCH || action == ASSISTANT_SEARCH

	fun queryOf(intent: Intent): String? = intent.getStringExtra(SearchManager.QUERY)
}
