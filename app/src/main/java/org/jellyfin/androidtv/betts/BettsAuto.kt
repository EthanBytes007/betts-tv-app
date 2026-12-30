package org.jellyfin.androidtv.betts

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.sdk.model.api.MediaSourceInfo
import timber.log.Timber
import java.util.UUID
import kotlin.math.abs

/**
 * The quality of what is playing. With Auto it follows the connection: the server sends one quality at a time,
 * so another one means that the video goes on from the same place in a new version.
 */
@OptIn(UnstableApi::class)
@Suppress("MagicNumber")
class BettsAuto(
	private val context: Context,
	private val preferences: UserPreferences,
	private val speed: BettsSpeed,
) {
	private val handler = Handler(Looper.getMainLooper())
	private var watch = BettsAutoWatch()
	private var item: UUID? = null
	private var picture: BettsPicture? = null
	private var owner: LifecycleOwner? = null
	private var job: Job? = null
	private var loop: Runnable? = null
	private var converting = false

	/** What the server is asked for. Null when nothing is known about the file, such as live TV. */
	var stream: BettsStream? = null
		private set

	private val saved get() = preferences[UserPreferences.maxBitrate]
	val isAuto get() = BettsQuality.of(saved) == BettsQuality.AUTO

	fun options(source: MediaSourceInfo?): List<BettsPicture.Option> {
		val now = stream?.let { if (it.quality == BettsQuality.ORIGINAL) picture?.label else it.quality.label }
		val options = BettsPicture.of(source)?.options(saved) ?: listOf(BettsQuality.AUTO, BettsQuality.ORIGINAL).map { BettsPicture.Option(it, it.label) }
		return options.map { if (it.quality == BettsQuality.AUTO && isAuto && now != null) it.copy(label = "${it.label} ($now)") else it }
	}

	fun picked(source: MediaSourceInfo?): BettsQuality =
		BettsPicture.of(source)?.picked(saved) ?: BettsQuality.of(saved).takeIf { it == BettsQuality.AUTO } ?: BettsQuality.ORIGINAL

	/** Picked in the player. */
	fun pick(quality: BettsQuality) {
		preferences[UserPreferences.maxBitrate] = quality.megabits
		item = null
	}

	/** Measures ahead of time, while a title's page is open, so that Play doesn't have to wait for it. */
	fun prepare(owner: LifecycleOwner) {
		if (isAuto && speed.known == null) owner.lifecycleScope.launch { speed.knownOrMeasured() }
	}

	/** Settles the quality before a title starts, then calls [ready]. Only Auto may need a moment, to measure. */
	fun choose(owner: LifecycleOwner, item: UUID, source: MediaSourceInfo?, ready: Runnable) {
		job?.cancel()
		this.owner = owner
		val picture = BettsPicture.of(source)
		val same = item == this.item && picture == this.picture
		this.picture = picture
		if (!same) {
			this.item = item
			watch = BettsAutoWatch()
			stream = if (picture == null || isAuto) null else picture.stream(saved)
		}
		if (picture == null || !isAuto || stream != null) return ready.run()

		val known = speed.known
		if (known != null) {
			set(picture.best(known), "for $known Mbps")
			return ready.run()
		}
		job = owner.lifecycleScope.launch {
			val measured = speed.knownOrMeasured()
			set(measured?.let(picture::best) ?: picture.original(), "for $measured Mbps")
			ready.run()
		}
	}

	/**
	 * Watches how the video loads, until [stop]. With [converting] the server makes another version of the file.
	 * [restart] has to start it again from the same place.
	 */
	fun follow(player: ExoPlayer, converting: Boolean, restart: Runnable) {
		stop()
		this.converting = converting
		val picture = picture ?: return
		if (!isAuto) return

		watch.starts(SystemClock.elapsedRealtime())
		var lastPosition = -1L
		loop = object : Runnable {
			override fun run() {
				val now = SystemClock.elapsedRealtime()
				val position = player.currentPosition
				val active = player.playWhenReady && (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING)
				if (lastPosition >= 0 && abs(position - lastPosition) > JUMP_MS) watch.jumped(now)
				lastPosition = position
				if (active) check(player, picture, now, position, restart) else watch.jumped(now)
				if (loop === this) handler.postDelayed(this, EVERY_MS)
			}
		}.also { handler.postDelayed(it, EVERY_MS) }
	}

	private fun check(player: ExoPlayer, picture: BettsPicture, now: Long, position: Long, restart: Runnable) {
		val current = stream ?: return
		val ahead = player.totalBufferedDuration
		val left = if (player.duration == C.TIME_UNSET) Long.MAX_VALUE else player.duration - position
		watch.loadedTo(now, position + ahead)

		if (watch.isSlow(now, player.playbackState == Player.STATE_BUFFERING, ahead, left, converting)) {
			val seen = DefaultBandwidthMeter.getSingletonInstance(context).bitrateEstimate / 1_000_000f
			// How fast this title itself came in says more. A short outage shouldn't mean the worst picture right away.
			val rate = (watch.loadRate() ?: 0.8f).coerceIn(0.25f, 0.8f)
			val estimate = minOf(seen, current.megabits * rate)
			val next = picture.best(estimate)
			speed.learn(estimate)
			if (next.megabits < current.megabits * 0.95f) {
				watch.wentDown(now)
				change(next, "down, $estimate Mbps with $ahead ms ready", restart)
			} else {
				// Already the lowest there is
				watch.jumped(now)
			}
		} else if (current.quality != BettsQuality.ORIGINAL && job?.isActive != true && watch.mayRise(now, ahead)) {
			job = owner?.lifecycleScope?.launch {
				val measured = speed.measureAgain() ?: return@launch
				val next = picture.best(measured * 0.85f)
				val better = next.quality < current.quality || next.megabits > current.megabits * 1.5f
				if (better && stream == current && loop != null && player.playWhenReady) change(next, "up, $measured Mbps", restart)
			}
		}
	}

	private fun change(next: BettsStream, why: String, restart: Runnable) {
		set(next, why)
		restart.run()
	}

	private fun set(next: BettsStream, why: String) {
		stream = next
		Timber.i("Auto: %s at %s Mbps, %s", next.quality.label, next.megabits, why)
	}

	fun stop() {
		loop?.let(handler::removeCallbacks)
		loop = null
		job?.cancel()
	}

	private companion object {
		const val EVERY_MS = 1_000L
		const val JUMP_MS = 4_000L
	}
}
