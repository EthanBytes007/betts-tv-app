package org.jellyfin.androidtv.betts

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager.PreloadStatus
import androidx.media3.exoplayer.source.preload.PreloadException
import androidx.media3.exoplayer.source.preload.PreloadManagerListener
import androidx.media3.exoplayer.source.preload.TargetPreloadStatusControl
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import timber.log.Timber

/** Loads as usual, but lets what plays now wait while the version that comes next is loaded over a slow connection. */
@OptIn(UnstableApi::class)
class BettsLoadControl(private val inner: LoadControl) : LoadControl {
	@Volatile
	var letNextGoFirst = false

	override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
		val wants = inner.shouldContinueLoading(parameters)
		val waits = letNextGoFirst && parameters.playerId != PlayerId.PRELOAD && parameters.bufferedDurationUs > ENOUGH_US
		return wants && !waits
	}

	override fun onPrepared(playerId: PlayerId) = inner.onPrepared(playerId)
	override fun onTracksSelected(
		parameters: LoadControl.Parameters,
		trackGroups: TrackGroupArray,
		trackSelections: Array<out ExoTrackSelection?>,
	) = inner.onTracksSelected(parameters, trackGroups, trackSelections)

	override fun onStopped(playerId: PlayerId) = inner.onStopped(playerId)
	override fun onReleased(playerId: PlayerId) = inner.onReleased(playerId)
	override fun getAllocator(playerId: PlayerId) = inner.getAllocator(playerId)
	override fun getBackBufferDurationUs(playerId: PlayerId) = inner.getBackBufferDurationUs(playerId)
	override fun retainBackBufferFromKeyframe(playerId: PlayerId) = inner.retainBackBufferFromKeyframe(playerId)
	override fun shouldStartPlayback(parameters: LoadControl.Parameters) = inner.shouldStartPlayback(parameters)
	override fun shouldContinuePreloading(
		playerId: PlayerId,
		timeline: Timeline,
		mediaPeriodId: MediaSource.MediaPeriodId,
		bufferedDurationUs: Long,
	) = inner.shouldContinuePreloading(playerId, timeline, mediaPeriodId, bufferedDurationUs)

	private companion object {
		const val ENOUGH_US = 3_000_000L
	}
}

/** Gets another version of what is playing ready in the background, so that the player can go on with it right away. */
@OptIn(UnstableApi::class)
class BettsHandover(
	private val context: Context,
	private val player: ExoPlayer,
	private val sources: MediaSource.Factory,
	private val renderers: RenderersFactory,
	private val loadControl: BettsLoadControl,
) {
	fun interface Done {
		fun onDone(ready: Boolean)
	}

	private var status = PreloadStatus.PRELOAD_STATUS_NOT_PRELOADED
	private var selector: DefaultTrackSelector? = null
	private var next: MediaItem? = null
	private var used: MediaItem? = null
	private var done: Done? = null
	private var manager: DefaultPreloadManager? = null

	private val listener = object : PreloadManagerListener {
		override fun onCompleted(mediaItem: MediaItem) = finish(mediaItem, true)
		override fun onError(exception: PreloadException) {
			Timber.w(exception, "Auto: the next version doesn't load")
			finish(exception.mediaItem, false)
		}
	}

	private fun finish(item: MediaItem, ready: Boolean) {
		if (item != next) return
		val callback = done ?: return
		done = null
		callback.onDone(ready)
	}

	/** Most movies never need this, so it isn't made before the first time. */
	private fun manager() = manager ?: DefaultPreloadManager.Builder(context, TargetPreloadStatusControl<Int, PreloadStatus> { status })
		.setMediaSourceFactory(sources)
		.setRenderersFactory(renderers)
		.setLoadControl(loadControl)
		.setTrackSelectorFactory { context -> DefaultTrackSelector(context).also { selector = it } }
		.setPreloadLooper(player.playbackLooper)
		.build()
		.also {
			it.addListener(listener)
			manager = it
		}

	/** Loads [item] from [at] on, for [duration] milliseconds. With [language] the right sound is there from the start. */
	@Suppress("LongParameterList")
	fun prepare(item: MediaItem, at: Long, duration: Long, language: String?, isSlow: Boolean, done: Done) {
		cancel()
		val manager = manager()
		(player.trackSelector as? DefaultTrackSelector)?.let { selector?.parameters = it.parameters.buildUpon().clearOverrides().setPreferredAudioLanguage(language).build() }
		status = PreloadStatus.specifiedRangeLoaded(at, duration)
		next = item
		this.done = done
		loadControl.letNextGoFirst = isSlow
		manager.add(item, 0)
		manager.invalidate()
	}

	/** Goes on with the prepared version. [at] has to be the place that it was prepared for. */
	fun use(at: Long): Boolean {
		val item = next ?: return false
		val source = manager?.getMediaSource(item) ?: return false
		settled()
		next = null
		done = null
		used = item
		player.setMediaSource(source, at)
		player.prepare()
		loadControl.letNextGoFirst = false
		return true
	}

	/** The new version plays, so there is nothing to keep ready anymore. */
	fun settled() {
		used?.let { manager?.remove(it) }
		used = null
	}

	fun cancel() {
		next?.let { manager?.remove(it) }
		next = null
		done = null
		loadControl.letNextGoFirst = false
	}

	fun release() {
		cancel()
		manager?.release()
		manager = null
	}
}
