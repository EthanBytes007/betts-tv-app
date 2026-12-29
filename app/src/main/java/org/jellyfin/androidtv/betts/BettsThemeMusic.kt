package org.jellyfin.androidtv.betts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.ui.playback.MediaManager
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.extensions.audioApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber
import java.util.UUID

/** The show whose theme song belongs to this page, or null when it has none. Seasons and episodes keep their show's song. */
fun themeOwner(item: BaseItemDto): UUID? = when (item.type) {
	BaseItemKind.SERIES -> item.id
	BaseItemKind.SEASON, BaseItemKind.EPISODE -> item.seriesId
	else -> null
}

/**
 * Plays a show's theme song once, quietly, while one of its pages is open. The song comes from the
 * server: a theme.mp3 in the show's folder. Only call this from the main thread.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class BettsThemeMusic(
	private val context: Context,
	private val api: ApiClient,
	private val source: HttpDataSource.Factory,
	private val music: MediaManager,
	private val preferences: UserPreferences,
) {
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
	private var job: Job? = null
	private var player: ExoPlayer? = null

	/** The show that is playing, or that has finished while its page stayed open. */
	private var owner: UUID? = null

	/** What happened with the last show, for the settings: it can only play a song that the server has. */
	var last by mutableStateOf<String?>(null)
		private set

	/** Still asking the server for the song. */
	private var looking = false

	/** The show an episode was started from. Coming back from it shouldn't start the song again. */
	private var watched: UUID? = null

	/** A page of a show, or of something else, is in front. */
	fun enter(item: BaseItemDto) {
		val new = themeOwner(item)
		if (new == null || !preferences[UserPreferences.themeMusic]) return stop()
		job?.cancel()
		if (new == owner && !looking) {
			// From a show to its season or episode: the song carries on
			job = scope.launch { fade(VOLUME) }
			return
		}

		release()
		owner = new
		looking = false
		val back = watched == new
		watched = null
		// Someone's own music goes first
		if (back || music.isPlayingAudio) return
		looking = true
		job = scope.launch {
			val song = try {
				withContext(Dispatchers.IO) { api.libraryApi.getThemeSongs(itemId = new).content.items.firstOrNull() }
			} catch (err: ApiClientException) {
				Timber.i(err, "Unable to look for a theme song")
				null
			}
			looking = false
			if (song == null) {
				last = "${item.seriesName ?: item.name}: no theme song on the server"
				return@launch
			}
			last = "${item.seriesName ?: item.name}: theme song found"
			start(api.audioApi.getAudioStreamUrl(itemId = song.id, static = true))
			fade(VOLUME)
		}
	}

	/** The page went away. Waits a moment, because the next page may belong to the same show. */
	fun leave() {
		job?.cancel()
		job = scope.launch {
			delay(NEXT_PAGE_MS)
			fade(0f)
			owner = null
			release()
		}
	}

	/** Something else is about to play. */
	fun playbackStarts() {
		owner?.let { watched = it }
		stop()
	}

	fun stop() {
		job?.cancel()
		owner = null
		release()
	}

	private fun start(address: String) {
		player = ExoPlayer.Builder(context)
			.setMediaSourceFactory(DefaultMediaSourceFactory(source))
			// Android stops the song when a movie or another app starts to play
			.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
			.build()
			.apply {
				addListener(object : Player.Listener {
					override fun onPlaybackStateChanged(state: Int) {
						if (state == Player.STATE_READY) Timber.i("Theme song started")
						if (state == Player.STATE_ENDED) release()
					}

					override fun onPlayerError(error: PlaybackException) {
						Timber.i(error, "Unable to play the theme song")
						last = "The last theme song couldn't be played: ${error.errorCodeName}"
						release()
					}
				})
				volume = 0f
				setMediaItem(MediaItem.fromUri(address))
				prepare()
				play()
			}
	}

	private suspend fun fade(to: Float) {
		val from = player?.volume ?: return
		repeat(STEPS) { step ->
			player?.volume = from + (to - from) * (step + 1) / STEPS
			delay(STEP_MS)
		}
	}

	private fun release() {
		player?.let {
			it.release()
			Timber.i("Theme song stopped")
		}
		player = null
	}

	private companion object {
		const val VOLUME = 0.35f
		const val NEXT_PAGE_MS = 500L
		const val STEPS = 12
		const val STEP_MS = 50L
	}
}
