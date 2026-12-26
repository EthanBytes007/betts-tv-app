package org.jellyfin.androidtv.betts

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.auth.repository.UserRepository
import org.jellyfin.androidtv.data.repository.UserViewsRepository
import org.jellyfin.androidtv.util.apiclient.getUrl
import org.jellyfin.androidtv.util.apiclient.itemBackdropImages
import org.jellyfin.androidtv.util.apiclient.itemImages
import org.jellyfin.androidtv.util.apiclient.parentBackdropImages
import org.jellyfin.androidtv.util.apiclient.parentImages
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.request.GetLatestMediaRequest
import timber.log.Timber
import java.time.LocalDateTime
import java.util.UUID

/** One newly added title, ready to show in the home banner. */
data class BettsTitle(
	val id: UUID,
	val name: String,
	val tag: String,
	val meta: String,
	val overview: String?,
	val backdropUrl: String,
	val logoUrl: String?,
	val playable: Boolean,
	val started: Boolean,
)

/**
 * Finds newly added movies and shows for the signed-in person. The list comes from the server's own
 * "latest" feed, one library at a time, so library access and parental controls are applied by the
 * server. Libraries a person hides from "latest" in their Jellyfin settings are left out too.
 */
class BettsNewTitles(
	private val api: ApiClient,
	private val userRepository: UserRepository,
	private val userViewsRepository: UserViewsRepository,
) {
	/** The newest titles, or null when the server couldn't be asked. */
	suspend fun load(): List<BettsTitle>? = withContext(Dispatchers.IO) {
		try {
			val hidden = userRepository.currentUser.value?.configuration?.latestItemsExcludes.orEmpty()
			val libraries = userViewsRepository.views.first()
				.filter { it.collectionType == null || it.collectionType in SHOWN_LIBRARIES }
				.filterNot { it.id in hidden }

			coroutineScope { libraries.map { async { latestIn(it.id) } }.awaitAll() }
				.flatten()
				.sortedByDescending { it.dateLastMediaAdded ?: it.dateCreated ?: LocalDateTime.MIN }
				// One slide per show
				.distinctBy { it.seriesId ?: it.id }
				.mapNotNull(::toTitle)
				.take(BettsLooks.settings.bannerTitles)
		} catch (err: ApiClientException) {
			Timber.w(err, "Unable to load new titles for the banner")
			null
		}
	}

	private suspend fun latestIn(library: UUID): List<BaseItemDto> = try {
		api.userLibraryApi.getLatestMedia(
			GetLatestMediaRequest(
				parentId = library,
				includeItemTypes = setOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE),
				fields = setOf(ItemFields.OVERVIEW, ItemFields.DATE_CREATED, ItemFields.DATE_LAST_MEDIA_ADDED),
				enableImageTypes = setOf(ImageType.PRIMARY, ImageType.BACKDROP, ImageType.LOGO),
				imageTypeLimit = 1,
				groupItems = true,
				limit = BettsLooks.settings.bannerTitles * 2,
			)
		).content
	} catch (err: ApiClientException) {
		// One bad library shouldn't hide the rest
		Timber.w(err, "Unable to load new titles from library $library")
		emptyList()
	}

	@Suppress("MagicNumber")
	private fun toTitle(item: BaseItemDto): BettsTitle? {
		val backdrop = item.itemBackdropImages.firstOrNull() ?: item.parentBackdropImages.firstOrNull() ?: return null
		val logo = item.itemImages[ImageType.LOGO] ?: item.parentImages[ImageType.LOGO]

		return BettsTitle(
			id = item.id,
			name = item.seriesName ?: item.name.orEmpty(),
			tag = bettsTag(item),
			meta = bettsMeta(item),
			overview = item.overview?.takeIf { it.isNotBlank() },
			backdropUrl = backdrop.getUrl(api, maxWidth = 1920),
			logoUrl = logo?.getUrl(api, maxWidth = 700),
			playable = item.type == BaseItemKind.MOVIE || item.type == BaseItemKind.EPISODE,
			started = (item.userData?.playbackPositionTicks ?: 0L) > 0L,
		)
	}

	private companion object {
		val SHOWN_LIBRARIES = setOf(CollectionType.MOVIES, CollectionType.TVSHOWS)
	}
}

fun bettsTag(item: BaseItemDto): String {
	val episodes = item.childCount ?: 0
	return when {
		item.type == BaseItemKind.MOVIE -> "New movie"
		item.type == BaseItemKind.EPISODE -> "New episode"
		episodes > 1 -> "$episodes new episodes"
		else -> "Recently added"
	}
}

@Suppress("MagicNumber")
fun bettsMeta(item: BaseItemDto): String = buildList {
	if (item.type == BaseItemKind.EPISODE) {
		val number = listOfNotNull(
			item.parentIndexNumber?.let { "S$it" },
			item.indexNumber?.let { "E$it" },
		).joinToString(" ")
		add(listOf(number, item.name.orEmpty()).filter { it.isNotBlank() }.joinToString(": "))
	} else {
		item.productionYear?.let { add(it.toString()) }
	}
	item.officialRating?.let(::add)
	val minutes = ((item.runTimeTicks ?: 0L) / 600_000_000L).toInt()
	if (minutes > 0 && item.type != BaseItemKind.SERIES) {
		add(if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m")
	}
}.filter { it.isNotBlank() }.joinToString("   ")
