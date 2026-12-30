package org.jellyfin.androidtv.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.betts.BettsHeard
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** What the search page shows. The last results stay while the next ones are on their way. */
data class SearchState(
	/** What [groups] are the results of. Empty before the first search. */
	val query: String = "",
	val loading: Boolean = false,
	val failed: Boolean = false,
	val groups: List<SearchResultGroup> = emptyList(),
)

class SearchViewModel(
	private val searchRepository: SearchRepository
) : ViewModel() {
	companion object {
		private val debounceDuration = 350.milliseconds
		private val TITLES_WAIT = 1500.milliseconds
		private const val LIKELY_TITLES = 500

		// In the order people look for them
		private val groups = listOf(
			R.string.lbl_movies to BaseItemKind.MOVIE,
			R.string.betts_shows to BaseItemKind.SERIES,
			R.string.lbl_people to BaseItemKind.PERSON,
			R.string.lbl_episodes to BaseItemKind.EPISODE,
			R.string.lbl_collections to BaseItemKind.BOX_SET,
			R.string.lbl_videos to BaseItemKind.VIDEO,
			R.string.lbl_programs to BaseItemKind.LIVE_TV_PROGRAM,
			R.string.channels to BaseItemKind.LIVE_TV_CHANNEL,
			R.string.lbl_playlists to BaseItemKind.PLAYLIST,
			R.string.lbl_artists to BaseItemKind.MUSIC_ARTIST,
			R.string.lbl_albums to BaseItemKind.MUSIC_ALBUM,
			R.string.lbl_songs to BaseItemKind.AUDIO,
			R.string.photo_albums to BaseItemKind.PHOTO_ALBUM,
			R.string.photos to BaseItemKind.PHOTO,
		)
	}

	private var searchJob: Job? = null
	private var asked = ""

	private val _state = MutableStateFlow(SearchState())
	val state = _state.asStateFlow()

	private val _newest = MutableStateFlow<List<BaseItemDto>?>(null)

	/** Something to look at before anything has been typed. Null until the server has answered. */
	val newest = _newest.asStateFlow()

	private var titles = emptyList<String>()
	private var titlesJob: Job? = null

	/** The library's titles, to understand what is said. Asked for once, by a page that can listen. */
	fun loadTitles() {
		if (titlesJob == null) titlesJob = viewModelScope.launch { titles = searchRepository.titles() }
	}

	/** The newest titles, for the TV to listen for. More would only slow it down. */
	fun likelyTitles() = titles.take(LIKELY_TITLES)

	/** What to search for, from the TV's guesses. */
	suspend fun understand(guesses: List<String>): String {
		withTimeoutOrNull(TITLES_WAIT) { titlesJob?.join() }
		return withContext(Dispatchers.Default) { BettsHeard.best(guesses, titles) }
	}

	init {
		viewModelScope.launch { _newest.value = searchRepository.newest().getOrNull().orEmpty() }
	}

	fun searchImmediately(query: String) = search(query, Duration.ZERO)

	fun searchDebounced(query: String) = search(query, debounceDuration)

	private fun search(query: String, wait: Duration) {
		val trimmed = query.trim()
		if (trimmed == asked && !_state.value.failed) return
		asked = trimmed
		searchJob?.cancel()

		if (trimmed.isEmpty()) {
			_state.value = SearchState()
			return
		}

		_state.update { it.copy(loading = true, failed = false) }
		searchJob = viewModelScope.launch {
			delay(wait)
			val results = groups.map { (label, kind) -> async { label to searchRepository.search(trimmed, setOf(kind)) } }.awaitAll()
			_state.value = SearchState(
				query = trimmed,
				// One kind the server can't search shouldn't hide the rest
				failed = results.all { (_, result) -> result.isFailure },
				groups = results.map { (label, result) -> SearchResultGroup(label, result.getOrNull().orEmpty()) }.filter { it.items.isNotEmpty() },
			)
		}
	}
}
