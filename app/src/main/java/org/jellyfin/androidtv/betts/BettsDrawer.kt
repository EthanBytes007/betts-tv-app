package org.jellyfin.androidtv.betts

import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.auth.repository.SessionRepository
import org.jellyfin.androidtv.auth.repository.UserRepository
import org.jellyfin.androidtv.data.repository.UserViewsRepository
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.dialog.DialogBase
import org.jellyfin.androidtv.ui.base.list.ListButton
import org.jellyfin.androidtv.ui.base.list.ListSection
import org.jellyfin.androidtv.ui.base.list.LocalRowSelected
import org.jellyfin.androidtv.ui.itemhandling.ItemLauncherHelper
import org.jellyfin.androidtv.ui.navigation.ActivityDestinations
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.ui.playback.MediaManager
import org.jellyfin.androidtv.ui.settings.compat.SettingsViewModel
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.CollectionType
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel
import timber.log.Timber
import java.util.UUID

/** Opens and closes the side menu. */
object BettsDrawer {
	const val HOME = "home"
	const val FAVORITES = "favorites"
	const val SEARCH = "search"

	/** A quick press of Left right after another is someone on their way to the start of a row. */
	private const val SETTLED_MS = 350L

	private var lastLeft = 0L
	private var settled = true

	/** Says which entry belongs to the page on the screen: one of the names above, or anything that holds a library's id. Null where there is no menu. */
	var page: () -> String? = { null }

	var place by mutableStateOf("")
		private set
	var visible by mutableStateOf(false)
		private set

	/** The libraries as they were last time, so the menu doesn't open empty. */
	internal var known: Pair<UUID, List<BaseItemDto>>? = null

	fun open() {
		place = page() ?: return
		visible = true
	}

	fun close() {
		visible = false
	}

	/** Call for every key before anything else gets it. */
	fun watch(event: KeyEvent) {
		if (event.keyCode != KeyEvent.KEYCODE_DPAD_LEFT || event.action != KeyEvent.ACTION_DOWN) return
		val now = SystemClock.uptimeMillis()
		settled = event.repeatCount == 0 && now - lastLeft > SETTLED_MS
		lastLeft = now
	}

	/** Call when Left was pressed and there is nothing further to the left. */
	fun openFromEdge(): Boolean {
		if (settled) open()
		return visible
	}
}

/** Where the libraries begin in the list, and how much stays in view above the current one. */
private const val LIBRARIES_AT = 6
private const val ROWS_ABOVE = 5

@Suppress("MagicNumber")
@DrawableRes
private fun iconOf(library: BaseItemDto) = when (library.collectionType) {
	CollectionType.MOVIES -> R.drawable.ic_movie
	CollectionType.TVSHOWS -> R.drawable.ic_tv
	CollectionType.MUSIC -> R.drawable.ic_album
	CollectionType.LIVETV -> R.drawable.ic_tv_guide
	CollectionType.HOMEVIDEOS, CollectionType.PHOTOS -> R.drawable.ic_photo
	CollectionType.TRAILERS -> R.drawable.ic_trailer
	CollectionType.MUSICVIDEOS -> R.drawable.ic_clapperboard
	CollectionType.BOXSETS -> R.drawable.ic_grid
	CollectionType.PLAYLISTS -> R.drawable.ic_next_up
	else -> R.drawable.ic_folder
}

/**
 * The side menu, with the same entries in the same order as on the website, and the two that the
 * website has at the top right. It lies over the page and is only drawn while it's open.
 */
@Suppress("LongMethod", "MagicNumber")
@Composable
fun BettsDrawerHost() {
	val navigation = koinInject<NavigationRepository>()
	val views = koinInject<UserViewsRepository>()
	val sessions = koinInject<SessionRepository>()
	val media = koinInject<MediaManager>()
	val settings = koinActivityViewModel<SettingsViewModel>()
	val user by koinInject<UserRepository>().currentUser.collectAsState()
	val activity = LocalActivity.current
	val scope = rememberCoroutineScope()
	var libraries by remember(user?.id) { mutableStateOf(BettsDrawer.known?.takeIf { it.first == user?.id }?.second.orEmpty()) }

	LaunchedEffect(BettsDrawer.visible, user?.id) {
		val id = user?.id
		if (!BettsDrawer.visible || id == null) return@LaunchedEffect
		views.views.catch { Timber.w(it, "Unable to get the libraries for the menu") }.collect {
			libraries = it.toList()
			BettsDrawer.known = id to libraries
		}
	}

	fun go(place: String, action: suspend () -> Unit) {
		BettsDrawer.close()
		if (place != BettsDrawer.place) scope.launch { action() }
	}

	val duration = 260
	DialogBase(
		visible = BettsDrawer.visible,
		onDismissRequest = BettsDrawer::close,
		contentAlignment = Alignment.TopStart,
		enterTransition = slideInHorizontally(tween(duration, easing = FastOutSlowInEasing)) { -it } + fadeIn(tween(duration)),
		exitTransition = slideOutHorizontally(tween(duration, easing = FastOutSlowInEasing)) { -it } + fadeOut(tween(duration)),
	) {
		val colors = BettsLooks.colors
		val current = remember { BettsDrawer.place.replace("-", "") }
		fun here(library: BaseItemDto) = library.id.toString().replace("-", "") in current
		// On a page without an entry of its own the selection starts at the top
		val elsewhere = remember { current !in listOf(BettsDrawer.HOME, BettsDrawer.FAVORITES, BettsDrawer.SEARCH) && libraries.none(::here) }

		LazyColumn(
			// With many libraries the current one can be further down
			state = rememberLazyListState((libraries.indexOfFirst(::here) + LIBRARIES_AT - ROWS_ABOVE).coerceAtLeast(0).takeIf { libraries.any(::here) } ?: 0),
			verticalArrangement = Arrangement.spacedBy(2.dp),
			contentPadding = PaddingValues(horizontal = 14.dp, vertical = 24.dp),
			modifier = Modifier
				.width(290.dp)
				.fillMaxHeight()
				.background(colors.surface)
				.background(Brush.verticalGradient(0f to colors.glow.copy(alpha = 0.85f), 0.4f to Color.Transparent))
				.onKeyEvent { event ->
					// Back to the page, the way it came
					if (event.key != Key.DirectionRight) return@onKeyEvent false
					if (event.type == KeyEventType.KeyDown) BettsDrawer.close()
					true
				},
		) {
			item { BettsLogo(Modifier.padding(start = 12.dp, bottom = 16.dp).height(28.dp), home = true) }
			item { Entry(R.drawable.ic_house, "Home", current == BettsDrawer.HOME, start = current == BettsDrawer.HOME || elsewhere) { go(BettsDrawer.HOME) { navigation.navigateHome() } } }
			item { Entry(R.drawable.ic_heart, "Favorites", current == BettsDrawer.FAVORITES) { go(BettsDrawer.FAVORITES) { navigation.navigateFromHome(Destinations.favorites) } } }
			item { Entry(R.drawable.ic_search, "Search", current == BettsDrawer.SEARCH) { go(BettsDrawer.SEARCH) { navigation.navigateFromHome(Destinations.search()) } } }

			if (libraries.isNotEmpty()) {
				item { Line() }
				item { ListSection(headingContent = { Text("Libraries") }) }
				items(libraries, key = { it.id }) { library ->
					Entry(iconOf(library), library.name.orEmpty(), here(library), start = here(library) && !elsewhere) {
						go(library.id.toString()) { navigation.navigateFromHome(ItemLauncherHelper.getWholeLibraryDestination(library)) }
					}
				}
			}

			item { Line() }
			item {
				Entry(R.drawable.ic_switch_users, "Switch profile", false) {
					BettsDrawer.close()
					media.clearAudioQueue()
					sessions.destroyCurrentSession()
					activity?.startActivity(ActivityDestinations.startup(activity))
					activity?.finishAfterTransition()
				}
			}
			item {
				Entry(R.drawable.ic_settings, "Settings", false) {
					BettsDrawer.close()
					settings.show()
				}
			}
		}
	}
}

@Suppress("MagicNumber")
@Composable
private fun Line() = Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().height(1.dp).background(Color(0x1FFFFFFF)))

/** [here] marks the page that is on the screen. The selection begins at [start]. */
@Suppress("MagicNumber")
@Composable
private fun Entry(@DrawableRes icon: Int, name: String, here: Boolean, start: Boolean = here, onClick: () -> Unit) {
	val requester = remember { FocusRequester() }
	var selected by remember { mutableStateOf(false) }

	// Nothing can be selected until the menu's own window has the remote
	val ready = LocalWindowInfo.current.isWindowFocused
	if (start) LaunchedEffect(ready) {
		if (!ready) return@LaunchedEffect
		repeat(20) {
			if (selected) return@LaunchedEffect
			requester.requestFocus()
			delay(50)
		}
	}

	ListButton(
		leadingContent = { Icon(painterResource(icon), contentDescription = null, tint = tint(here), modifier = Modifier.size(20.dp)) },
		headingContent = { Text(name, color = tint(here), maxLines = 1) },
		onClick = onClick,
		modifier = Modifier.focusRequester(requester).onFocusChanged { selected = it.isFocused },
	)
}

@Composable
private fun tint(here: Boolean) = when {
	LocalRowSelected.current -> BettsLooks.colors.onAccent
	here -> BettsLooks.colors.lamp
	else -> Color.White
}
