package org.jellyfin.androidtv.betts

import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import timber.log.Timber

/** How fast the connection to the server is, in megabits per second. */
@Suppress("MagicNumber")
class BettsSpeed(private val api: ApiClient) {
	private val measuring = Mutex()
	private var last: Float? = null
	private var lastAt = 0L

	/** The last known speed, unless it's too old to rely on. */
	val known get() = last?.takeIf { SystemClock.elapsedRealtime() - lastAt < KEEP_MS }

	/** Learned while something was playing. */
	fun learn(megabits: Float) {
		last = megabits
		lastAt = SystemClock.elapsedRealtime()
	}

	suspend fun knownOrMeasured(): Float? = measuring.withLock { known ?: measure() }

	suspend fun measureAgain(): Float? = measuring.withLock { measure() }

	/** Downloads a little from the server, and more when that was too quick to say anything. */
	private suspend fun measure(): Float? = withContext(Dispatchers.IO) {
		var speed: Float? = null
		for (size in SIZES) {
			val start = SystemClock.elapsedRealtime()
			val done = try {
				withTimeoutOrNull(LONGEST_MS) { api.mediaInfoApi.getBitrateTestBytes(size).content.size }
			} catch (e: CancellationException) {
				throw e
			} catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
				Timber.w(e, "Unable to measure the connection")
				break
			}
			val took = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1)
			val megabits = size * 8f / 1000f / took
			// Not even done in time, so it's slower than this
			if (done == null) {
				speed = minOf(speed ?: megabits, megabits) * 0.8f
				break
			}
			speed = maxOf(speed ?: 0f, megabits)
			if (took > ENOUGH_MS) break
		}
		Timber.i("Auto: the connection does %s Mbps", speed)
		speed?.also(::learn)
	}

	private companion object {
		val SIZES = listOf(300_000, 3_000_000, 12_000_000)
		const val ENOUGH_MS = 700L
		const val LONGEST_MS = 5_000L
		const val KEEP_MS = 600_000L
	}
}
