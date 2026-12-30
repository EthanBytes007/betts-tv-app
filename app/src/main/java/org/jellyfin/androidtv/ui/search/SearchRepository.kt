package org.jellyfin.androidtv.ui.search

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.data.repository.ItemRepository
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.personsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber

interface SearchRepository {
	suspend fun search(
		searchTerm: String,
		itemTypes: Collection<BaseItemKind>,
	): Result<List<BaseItemDto>>

	/** The movies and shows that were added last. */
	suspend fun newest(): Result<List<BaseItemDto>>

	/** The names of the movies and shows this person may see, newest first. Empty when the server doesn't answer. */
	suspend fun titles(): List<String>
}

class SearchRepositoryImpl(
	private val apiClient: ApiClient
) : SearchRepository {
	companion object {
		private const val QUERY_LIMIT = 25
		private const val NEWEST_LIMIT = 15
		private const val TITLES_LIMIT = 6000
	}

	override suspend fun titles(): List<String> = try {
		val request = GetItemsRequest(
			includeItemTypes = setOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
			sortBy = setOf(ItemSortBy.DATE_CREATED),
			sortOrder = setOf(SortOrder.DESCENDING),
			limit = TITLES_LIMIT,
			recursive = true,
			enableImages = false,
			enableUserData = false,
			enableTotalRecordCount = false,
		)
		withContext(Dispatchers.IO) { apiClient.itemsApi.getItems(request).content }.items.mapNotNull { it.name }.distinct()
	} catch (e: ApiClientException) {
		Timber.w(e, "Failed to get the titles for voice search")
		emptyList()
	}

	override suspend fun newest(): Result<List<BaseItemDto>> = try {
		val request = GetItemsRequest(
			includeItemTypes = setOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
			sortBy = setOf(ItemSortBy.DATE_CREATED),
			sortOrder = setOf(SortOrder.DESCENDING),
			limit = NEWEST_LIMIT,
			imageTypeLimit = 1,
			fields = ItemRepository.browseFields,
			recursive = true,
			enableTotalRecordCount = false,
		)
		Result.success(withContext(Dispatchers.IO) { apiClient.itemsApi.getItems(request).content }.items)
	} catch (e: ApiClientException) {
		Timber.w(e, "Failed to get the newest items")
		Result.failure(e)
	}

	override suspend fun search(
		searchTerm: String,
		itemTypes: Collection<BaseItemKind>,
	): Result<List<BaseItemDto>> = try {
		var request = GetItemsRequest(
			searchTerm = searchTerm,
			limit = QUERY_LIMIT,
			imageTypeLimit = 1,
			includeItemTypes = itemTypes,
			fields = ItemRepository.browseFields,
			recursive = true,
			enableTotalRecordCount = false,
		)

		// Special case for video row
		if (itemTypes.size == 1 && itemTypes.first() == BaseItemKind.VIDEO) {
			request = request.copy(
				mediaTypes = setOf(MediaType.VIDEO),
				includeItemTypes = null,
				excludeItemTypes = setOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE, BaseItemKind.TV_CHANNEL)
			)
		}

		val result = withContext(Dispatchers.IO) {
			// The server only finds people when they are asked for separately
			if (itemTypes.singleOrNull() == BaseItemKind.PERSON) {
				apiClient.personsApi.getPersons(limit = QUERY_LIMIT, searchTerm = searchTerm, imageTypeLimit = 1).content
			} else {
				apiClient.itemsApi.getItems(request).content
			}
		}

		Result.success(result.items)
	} catch (e: ApiClientException) {
		Timber.e(e, "Failed to search for items")
		Result.failure(e)
	}
}
