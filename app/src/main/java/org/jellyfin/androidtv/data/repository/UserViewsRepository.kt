package org.jellyfin.androidtv.data.repository

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.retry
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.extensions.userViewsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.CollectionType
import kotlin.time.Duration.Companion.milliseconds

interface UserViewsRepository {
	val views: Flow<Collection<BaseItemDto>>

	fun isSupported(collectionType: CollectionType?): Boolean
	fun allowViewSelection(collectionType: CollectionType?): Boolean
	fun allowGridView(collectionType: CollectionType?): Boolean
}

class UserViewsRepositoryImpl(
	private val api: ApiClient,
) : UserViewsRepository {
	private class Answer(val token: String?, val at: Long, val views: List<BaseItemDto>)

	private val asking = Mutex()
	private var last: Answer? = null

	override val views = flow {
		// The home screen asks from a few places at once, and one answer is enough for all of them
		val answer = asking.withLock {
			val token = api.accessToken
			last?.takeIf { it.token == token && SystemClock.elapsedRealtime() - it.at < KEEP_MS }
				?: Answer(token, SystemClock.elapsedRealtime(), api.userViewsApi.getUserViews().content.items.filter { isSupported(it.collectionType) }).also { last = it }
		}
		emit(answer.views)
	}.retry(RETRIES) { err ->
		// A server can turn down a request for a moment, such as right after signing in
		(err is ApiClientException).also { again -> if (again) delay(RETRY_DELAY) }
	}.flowOn(Dispatchers.IO)

	override fun isSupported(collectionType: CollectionType?) = collectionType !in unsupportedCollectionTypes
	override fun allowViewSelection(collectionType: CollectionType?) = collectionType !in disallowViewSelectionCollectionTypes
	override fun allowGridView(collectionType: CollectionType?) = collectionType !in disallowGridViewCollectionTypes

	private companion object {
		private const val RETRIES = 3L
		private const val KEEP_MS = 5_000L
		private val RETRY_DELAY = 700.milliseconds

		private val unsupportedCollectionTypes = arrayOf(
			CollectionType.BOOKS,
			CollectionType.FOLDERS
		)

		private val disallowViewSelectionCollectionTypes = arrayOf(
			CollectionType.LIVETV,
			CollectionType.MUSIC,
			CollectionType.PHOTOS,
		)

		private val disallowGridViewCollectionTypes = arrayOf(
			CollectionType.LIVETV,
			CollectionType.MUSIC
		)
	}
}
