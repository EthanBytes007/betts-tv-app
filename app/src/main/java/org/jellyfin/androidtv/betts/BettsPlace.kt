package org.jellyfin.androidtv.betts

import android.content.Context
import androidx.core.content.edit
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import java.util.UUID

/**
 * The title someone was at when the app handed over to another one, such as YouTube for a trailer. Android may close
 * the app in the meantime, or they come back with the TV's home button. Both start it from the beginning.
 */
class BettsPlace(context: Context) {
	private val store = context.getSharedPreferences("betts_place", Context.MODE_PRIVATE)

	/** Where the app goes on once it's in front again. That can be the same screen as before or a new one. */
	var next: UUID? = null

	/** Written right away, because Android doesn't wait when it needs the memory. */
	fun leave(item: UUID, user: UUID, now: Long = System.currentTimeMillis()) = store.edit(commit = true) {
		putString(KEY_ITEM, item.toString())
		putString(KEY_USER, user.toString())
		putLong(KEY_SINCE, now)
	}

	val isWaiting get() = isRecent(store.getLong(KEY_SINCE, 0L), System.currentTimeMillis())

	/** Where to go on, for the one who was there. */
	fun take(user: UUID?): UUID? {
		val item = store.getString(KEY_ITEM, null)?.toUUIDOrNull()
		val isTheirs = user != null && store.getString(KEY_USER, null)?.toUUIDOrNull() == user
		val isInTime = isWaiting
		clear()
		return item?.takeIf { isTheirs && isInTime }
	}

	fun clear() {
		if (store.contains(KEY_SINCE)) store.edit { clear() }
	}

	companion object {
		private const val KEY_ITEM = "item"
		private const val KEY_USER = "user"
		private const val KEY_SINCE = "since"
		private const val KEEP_MS = 3_600_000L

		fun isRecent(since: Long, now: Long) = now - since in 0 until KEEP_MS
	}
}
