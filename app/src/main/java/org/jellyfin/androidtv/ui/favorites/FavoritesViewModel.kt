package org.jellyfin.androidtv.ui.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.betts.BettsRow
import org.jellyfin.androidtv.data.repository.ItemRepository
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.personsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber

/** [rows] is null until the server has answered. */
data class FavoritesState(val rows: List<BettsRow>? = null, val failed: Boolean = false)

class FavoritesViewModel(private val api: ApiClient) : ViewModel() {
	private companion object {
		const val LIMIT = 200

		// The website's order
		val KINDS = listOf(
			"Movies" to BaseItemKind.MOVIE,
			"Shows" to BaseItemKind.SERIES,
			"Episodes" to BaseItemKind.EPISODE,
			"Videos" to BaseItemKind.VIDEO,
			"Collections" to BaseItemKind.BOX_SET,
			"Playlists" to BaseItemKind.PLAYLIST,
			"People" to BaseItemKind.PERSON,
			"Artists" to BaseItemKind.MUSIC_ARTIST,
			"Albums" to BaseItemKind.MUSIC_ALBUM,
			"Songs" to BaseItemKind.AUDIO,
		)
	}

	private val _state = MutableStateFlow(FavoritesState())
	val state = _state.asStateFlow()
	private var job: Job? = null

	fun load() {
		job?.cancel()
		job = viewModelScope.launch {
			val found = KINDS.map { (name, kind) -> async(Dispatchers.IO) { name to favorites(kind) } }.awaitAll()
			val failed = found.all { (_, items) -> items == null }
			// What was there is better than nothing
			if (failed && !_state.value.rows.isNullOrEmpty()) return@launch
			_state.value = FavoritesState(found.map { (name, items) -> BettsRow(name, items.orEmpty()) }.filter { it.items.isNotEmpty() }, failed)
		}
	}

	private suspend fun favorites(kind: BaseItemKind): List<BaseItemDto>? = try {
		if (kind == BaseItemKind.PERSON) api.personsApi.getPersons(limit = LIMIT, isFavorite = true, imageTypeLimit = 1).content.items
		else api.itemsApi.getItems(
			GetItemsRequest(
				filters = setOf(ItemFilter.IS_FAVORITE),
				includeItemTypes = setOf(kind),
				sortBy = setOf(ItemSortBy.SORT_NAME),
				limit = LIMIT,
				imageTypeLimit = 1,
				fields = ItemRepository.browseFields,
				recursive = true,
				enableTotalRecordCount = false,
			)
		).content.items
	} catch (err: ApiClientException) {
		Timber.w(err, "Unable to get favorites of $kind")
		null
	}
}
