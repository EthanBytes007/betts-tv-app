package org.jellyfin.androidtv.betts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import java.util.UUID

/**
 * The title someone was at when the app handed over to another one, such as YouTube for a trailer. Android may close
 * the app in the meantime, or they come back with the TV's home button. Both start it from the beginning.
 * It counts for the next time the app opens, unless the TV was turned off in between.
 */
class BettsPlace(private val context: Context) {
	private val store = context.getSharedPreferences("betts_place", Context.MODE_PRIVATE)

	/** Only helps while the app is still there. After that [isSameSitting] has to tell. */
	private val turnedOff = object : BroadcastReceiver() {
		override fun onReceive(context: Context, intent: Intent) = clear()
	}
	private var isListening = false

	/** Where the app goes on once it's in front again, when it had to start from the beginning. */
	var next: UUID? = null

	/** Written right away, because Android doesn't wait when it needs the memory. */
	fun leave(item: UUID, user: UUID) {
		store.edit(commit = true) {
			putString(KEY_ITEM, item.toString())
			putString(KEY_USER, user.toString())
			putLong(KEY_ASLEEP, asleep())
			putInt(KEY_BOOTS, boots())
		}
		if (!isListening) context.registerReceiver(turnedOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
		isListening = true
	}

	val isWaiting get() = store.contains(KEY_ITEM) &&
		isSameSitting(store.getLong(KEY_ASLEEP, 0L), asleep(), store.getInt(KEY_BOOTS, 0), boots())

	/** Where to go on, for the one who was there. */
	fun take(user: UUID?): UUID? {
		val item = store.getString(KEY_ITEM, null)?.toUUIDOrNull()
		val isTheirs = user != null && store.getString(KEY_USER, null)?.toUUIDOrNull() == user
		val isStillOn = isWaiting
		clear()
		return item?.takeIf { isTheirs && isStillOn }
	}

	fun clear() {
		if (isListening) context.unregisterReceiver(turnedOff)
		isListening = false
		if (store.contains(KEY_ITEM)) store.edit { clear() }
	}

	/** How long the TV has been in deep sleep since it started. One clock stops for that, and the other doesn't. */
	private fun asleep() = SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()

	private fun boots() = Settings.Global.getInt(context.contentResolver, "boot_count", 0)

	companion object {
		private const val KEY_ITEM = "item"
		private const val KEY_USER = "user"
		private const val KEY_ASLEEP = "asleep"
		private const val KEY_BOOTS = "boots"
		private const val NAP_MS = 5_000L

		/** Whether the TV stayed on. */
		fun isSameSitting(asleepThen: Long, asleepNow: Long, bootsThen: Int, bootsNow: Int) =
			bootsThen == bootsNow && asleepNow - asleepThen in -NAP_MS..NAP_MS
	}
}
