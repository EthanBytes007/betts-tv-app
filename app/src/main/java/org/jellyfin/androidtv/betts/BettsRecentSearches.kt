package org.jellyfin.androidtv.betts

import android.content.Context
import androidx.core.content.edit
import org.jellyfin.androidtv.auth.repository.SessionRepository

private const val MOST = 6

/** The newest search first, each one once. */
fun withSearch(before: List<String>, query: String): List<String> {
	val new = query.trim()
	return if (new.isEmpty()) before else (listOf(new) + before.filterNot { it.equals(new, ignoreCase = true) }).take(MOST)
}

/** What someone looked for lately, on this TV. Everyone has their own list. */
class BettsRecentSearches(context: Context, private val sessions: SessionRepository) {
	private val store = context.getSharedPreferences("betts_searches", Context.MODE_PRIVATE)
	private val key get() = sessions.currentSession.value?.userId?.toString()

	val all: List<String> get() = key?.let { store.getString(it, null) }.orEmpty().lines().filter { it.isNotBlank() }

	fun add(query: String) {
		val key = key ?: return
		store.edit { putString(key, withSearch(all, query).joinToString("\n")) }
	}

	fun clear() {
		val key = key ?: return
		store.edit { remove(key) }
	}
}
