package org.jellyfin.androidtv.betts

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
		if (known == null && (measure() ?: 0f) < FAST) forget()
	}

	suspend fun measureAgain(): Float? = measuring.withLock { measure() }

	/** Downloads from the server for a moment. Nothing is kept, since a TV has little memory. */
	private suspend fun measure(): Float? = withContext(Dispatchers.IO) {
		val meter = BettsMeter()
		val source = http.createDataSource()
		try {
			withTimeoutOrNull(LONGEST_MS) { runInterruptible { download(source, meter) } }
		} catch (e: CancellationException) {
			throw e
		} catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
			ensureActive()
			Timber.w(e, "Unable to measure the connection")
		} finally {
			runCatching { source.close() }
		}
		meter.megabits.also { megabits ->
			Timber.i("Auto: the connection does %s Mbps (%s bytes in %s ms)", megabits, meter.total, meter.duration)
			if (megabits != null) last = Known(megabits, api.baseUrl, SystemClock.elapsedRealtime())
		}
	}

	private fun download(source: HttpDataSource, meter: BettsMeter) {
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
		} while (count != C.RESULT_END_OF_INPUT && meter.duration < if ((meter.megabits ?: 0f) < SLOW) LONGER_MS else ENOUGH_MS)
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
	}
}
