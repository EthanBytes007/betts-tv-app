package org.jellyfin.androidtv.betts

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.util.AuthorizationHeaderBuilder
import timber.log.Timber

/** How fast the connection to the server is, in megabits per second. */
@OptIn(UnstableApi::class)
@Suppress("MagicNumber")
class BettsSpeed(private val api: ApiClient, private val http: HttpDataSource.Factory) {
	private data class Known(val megabits: Float, val server: String?, val at: Long)

	private val measuring = Mutex()

	@Volatile
	private var last: Known? = null

	/** Until then it makes no sense to measure ahead, since that just turned out too slow to say anything. */
	private var notAheadUntil = 0L

	/** The last known speed, unless it's too old or from another server. */
	val known get() = last?.takeIf { it.server == api.baseUrl && SystemClock.elapsedRealtime() - it.at < KEEP_MS }?.megabits

	/** It still does what it did. */
	fun confirm() {
		if (known != null) last = last?.copy(at = SystemClock.elapsedRealtime())
	}

	fun forget() {
		last = null
	}

	suspend fun knownOrMeasured(): Float? = measuring.withLock { known ?: measure() }

	/**
	 * Measures while other things load. That can only make it look slower than it is, so a low number isn't kept
	 * and Play measures again.
	 */
	suspend fun measureAhead() = measuring.withLock {
		if (known != null || SystemClock.elapsedRealtime() < notAheadUntil) return@withLock
		// A slow connection isn't worth a longer look, because that isn't kept
		if ((measure(ENOUGH_MS) ?: 0f) < FAST) {
			forget()
			notAheadUntil = SystemClock.elapsedRealtime() + NOT_AHEAD_MS
		}
	}

	suspend fun measureAgain(): Float? = measuring.withLock { measure() }

	/** Downloads from the server for a moment. Nothing is kept, since a TV has little memory. */
	private suspend fun measure(whenSlow: Long = LONGER_MS): Float? {
		val meter = BettsMeter()
		// On its own, since a connection that hangs can't be interrupted and Play shouldn't wait for that
		val download = CoroutineScope(Dispatchers.IO).async {
			val source = http.createDataSource()
			try {
				runInterruptible { download(source, meter, whenSlow) }
			} finally {
				runCatching { source.close() }
			}
		}
		try {
			withTimeoutOrNull(LONGEST_MS) { download.await() }
		} catch (e: CancellationException) {
			throw e
		} catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
			currentCoroutineContext().ensureActive()
			Timber.w(e, "Unable to measure the connection")
		} finally {
			download.cancel()
		}
		return meter.megabits.also { megabits ->
			Timber.i("Auto: the connection does %s Mbps (%s bytes in %s ms)", megabits, meter.total, meter.duration)
			if (megabits != null) last = Known(megabits, api.baseUrl, SystemClock.elapsedRealtime())
		}
	}

	private fun download(source: HttpDataSource, meter: BettsMeter, whenSlow: Long) {
		val authorization = AuthorizationHeaderBuilder.buildHeader(
			clientName = api.clientInfo.name,
			clientVersion = api.clientInfo.version,
			deviceId = api.deviceInfo.id,
			deviceName = api.deviceInfo.name,
			accessToken = api.accessToken,
		)
		source.open(
			DataSpec.Builder()
				.setUri(api.mediaInfoApi.getBitrateTestBytesUrl(MOST_BYTES).toUri())
				.setHttpRequestHeaders(mapOf("Authorization" to authorization))
				.build()
		)
		val buffer = ByteArray(64 * 1024)
		do {
			val count = source.read(buffer, 0, buffer.size)
			if (count > 0) meter.add(SystemClock.elapsedRealtime(), count)
		} while (count != C.RESULT_END_OF_INPUT && !isEnough(meter, whenSlow))
	}

	private fun isEnough(meter: BettsMeter, whenSlow: Long): Boolean {
		val duration = meter.duration
		return duration >= whenSlow || duration >= ENOUGH_MS && (meter.megabits ?: 0f) >= SLOW
	}

	private companion object {
		const val MOST_BYTES = 20_000_000
		const val ENOUGH_MS = 1_800L

		/** Below this many megabits a hiccup makes a big difference, so it takes longer. */
		const val SLOW = 4f
		const val FAST = 25f
		const val LONGER_MS = 3_500L
		const val LONGEST_MS = 5_000L
		const val KEEP_MS = 600_000L
		const val NOT_AHEAD_MS = 120_000L
	}
}
