package org.jellyfin.androidtv.betts

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.auth.repository.UserRepository
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.sdk.model.api.MediaSourceInfo
import timber.log.Timber
import java.util.UUID
import kotlin.math.abs

/**
 * The quality of what is playing. With Auto it follows the connection: the server sends one quality at a time,
 * so another one means that the player goes on with a new version, which it gets ready beforehand.
 */
@OptIn(UnstableApi::class)
@Suppress("MagicNumber")
class BettsAuto(
	private val context: Context,
	private val preferences: UserPreferences,
	private val speed: BettsSpeed,
	private val users: UserRepository,
) {
	/** What the stream was chosen for. Anything else has to be chosen again, also after a change in the settings. */
	private data class Title(val item: UUID, val picture: BettsPicture?, val saved: String)

	private val handler = Handler(Looper.getMainLooper())
	private var watch = BettsAutoWatch()
	private var title: Title? = null
	private var canConvert = true
	private var failures = 0

	/** What plays, and the setting that it was for. While the next version is prepared, [stream] is already that one. */
	private var streamBefore: BettsStream? = null
	private var savedBefore = ""
	private var picture: BettsPicture? = null
	private var owner: LifecycleOwner? = null
	private var job: Job? = null
	private var loop: Runnable? = null
	private var converting = false

	/** What the server is asked for. Null when nothing is known about the file, such as live TV. */
	var stream: BettsStream? = null
		private set

	private val saved get() = preferences[UserPreferences.maxBitrate]

	/** Some profiles only get files as they are. Anything else would be refused, so it isn't offered either. */
	private val mayConvert get() = users.currentUser.value?.policy?.enableVideoPlaybackTranscoding != false

	/** This title plays as it is, whatever the setting says. */
	private val hasFallenBack get() = !isAuto && !canConvert && stream?.quality == BettsQuality.ORIGINAL
	val isAuto get() = BettsQuality.of(saved) == BettsQuality.AUTO

	fun options(source: MediaSourceInfo?): List<BettsPicture.Option> {
		if (!mayConvert) return listOf(BettsPicture.Option(BettsQuality.ORIGINAL, BettsPicture.of(source)?.options(saved)?.get(1)?.label ?: BettsQuality.ORIGINAL.label))
		val now = stream?.let { if (it.quality == BettsQuality.ORIGINAL) picture?.label else it.quality.label }
		// Nothing is known about live TV, so everything but Auto is there
		val options = BettsPicture.of(source)?.options(saved) ?: BettsQuality.entries.minus(BettsQuality.AUTO).map { BettsPicture.Option(it, it.label) }
		return options.map { if (it.quality == BettsQuality.AUTO && isAuto && now != null) it.copy(label = "${it.label} ($now)") else it }
	}

	fun picked(source: MediaSourceInfo?): BettsQuality =
		if (!mayConvert || hasFallenBack) BettsQuality.ORIGINAL else BettsPicture.of(source)?.picked(saved) ?: BettsQuality.of(saved).takeIf { it != BettsQuality.AUTO } ?: BettsQuality.ORIGINAL

	/** Picked in the player. What plays goes on meanwhile, and [change] or [same] is called once it's clear what to do. */
	fun pick(owner: LifecycleOwner, quality: BettsQuality, change: Runnable, same: Runnable) {
		stop()
		preferences[UserPreferences.maxBitrate] = quality.megabits
		val picture = picture
		if (picture == null) {
			title = null
			return change.run()
		}
		val settle = { next: BettsStream ->
			title = title?.copy(saved = saved)
			canConvert = true
			failures = 0
			val isSame = next == streamBefore
			set(next, "picked")
			if (isSame) same.run() else change.run()
		}
		if (!isAuto) return settle(picture.stream(saved))
		speed.known?.let { return settle(picture.best(it)) }
		job = owner.lifecycleScope.launch { settle(speed.knownOrMeasured()?.let(picture::best) ?: picture.original()) }
	}

	/** The change to another quality didn't work out, and what was playing still does. */
	fun undo() {
		stream = streamBefore
		failures++
		if (savedBefore != saved) {
			preferences[UserPreferences.maxBitrate] = savedBefore
			title = title?.copy(saved = savedBefore)
			failures = MOST_FAILURES
			Toast.makeText(context, R.string.betts_quality_failed, Toast.LENGTH_LONG).show()
		}
		// Once could be the connection
		if (failures >= MOST_FAILURES) canConvert = false
		Timber.i("Auto: stays at %s", stream?.quality?.label)
	}

	/**
	 * The server couldn't make a lower quality, for example because it may not do so for this profile.
	 * Whether there's still the original to try. It's for this title only, so the setting stays what it was.
	 */
	fun fallBack(): Boolean {
		val picture = picture ?: return false
		if (stream == null || stream?.quality == BettsQuality.ORIGINAL) return false
		canConvert = false
		if (!isAuto) Toast.makeText(context, R.string.betts_quality_failed, Toast.LENGTH_LONG).show()
		set(picture.original(), "since the server gives nothing else")
		return true
	}

	/** The player closes. The next time starts with a fresh look at the connection. */
	fun end() {
		stop()
		title = null
		picture = null
		stream = null
		streamBefore = null
		owner = null
	}

	/** Whether what comes next takes a lot of memory. */
	val isHeavy get() = (stream?.megabits ?: 0f) > 30f

	/** Measures ahead of time, while a title's page is open, so that Play doesn't have to wait for it. */
	fun prepare(owner: LifecycleOwner) {
		if (isAuto && mayConvert && speed.known == null) owner.lifecycleScope.launch {
			// The page's own pictures go first, they would only slow each other down
			delay(PAGE_LOADS_MS)
			if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) speed.measureAhead()
		}
	}

	/** Settles the quality before a title starts, then calls [ready]. Only Auto may need a moment, to measure. */
	fun choose(owner: LifecycleOwner, item: UUID, source: MediaSourceInfo?, ready: Runnable) {
		stop()
		this.owner = owner
		val picture = BettsPicture.of(source)
		val title = Title(item, picture, saved)
		this.picture = picture
		if (title != this.title) {
			this.title = title
			canConvert = true
			failures = 0
			watch = BettsAutoWatch()
			stream = when {
				!mayConvert -> picture?.original() ?: BettsStream(BettsQuality.ORIGINAL, BettsQuality.ORIGINAL.megabits.toFloat())
				picture == null || isAuto -> null
				else -> picture.stream(saved)
			}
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
		streamBefore = stream
		savedBefore = saved
		val picture = picture ?: return
		if (!isAuto || !canConvert || !mayConvert) return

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
		// Faster playback needs the video sooner
		val pace = player.playbackParameters.speed.coerceAtLeast(1f)
		watch.loadedTo(now, position + ahead)

		if (watch.isSlow(now, player.playbackState == Player.STATE_BUFFERING, ahead, left, converting)) {
			val seen = DefaultBandwidthMeter.getSingletonInstance(context).bitrateEstimate / 1_000_000f / pace
			// How fast this title itself came in says more. A short outage shouldn't mean the worst picture right away.
			val rate = (watch.loadRate()?.div(pace) ?: 0.8f).coerceIn(0.25f, 0.8f)
			val estimate = minOf(seen, current.megabits * rate)
			val next = picture.best(estimate)
			// Good enough for now, but the next title should find out for itself
			speed.forget()
			if (next.megabits < current.megabits * 0.95f) {
				watch.wentDown(now)
				change(next, "down, $estimate Mbps with $ahead ms ready", restart)
			} else {
				// Already the lowest there is
				watch.jumped(now)
			}
		} else if (current.quality == BettsQuality.ORIGINAL) {
			// So that the next episode doesn't have to wait for a measurement
			if (ahead > ENOUGH_AHEAD_MS) speed.confirm()
		} else if (left > WORTH_IT_MS && job?.isActive != true && watch.mayRise(now, ahead)) {
			job = owner?.lifecycleScope?.launch {
				val measured = speed.measureAgain()
				if (stream != current || loop == null) return@launch
				val next = measured?.let { picture.best(it * 0.85f / pace) }
				val isBetter = next != null && (next.quality < current.quality || next.megabits > current.megabits * 1.5f)
				if (next == null || !isBetter) watch.foundNothing(SystemClock.elapsedRealtime())
				else if (player.playWhenReady) change(next, "up, $measured Mbps", restart)
			}
		}
	}

	private fun change(next: BettsStream, why: String, restart: Runnable) {
		stop()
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
		const val MOST_FAILURES = 3
		const val EVERY_MS = 1_000L
		const val PAGE_LOADS_MS = 1_500L
		const val JUMP_MS = 4_000L
		const val ENOUGH_AHEAD_MS = 20_000L

		/** With less than this to go, a better picture isn't worth the interruption. */
		const val WORTH_IT_MS = 180_000L
	}
}
