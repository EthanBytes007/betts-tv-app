package org.jellyfin.androidtv.ui.home

import org.jellyfin.androidtv.betts.rememberBettsLook
import org.jellyfin.androidtv.betts.BettsUpdatePrompt
import org.jellyfin.androidtv.betts.BettsLooks
import android.os.Bundle
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.IntOffset
import androidx.fragment.app.Fragment
import androidx.fragment.compose.AndroidFragment
import androidx.fragment.compose.content
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.auth.repository.ServerRepository
import org.jellyfin.androidtv.auth.repository.SessionRepository
import org.jellyfin.androidtv.betts.BettsBanner
import org.jellyfin.androidtv.betts.BettsBannerHeight
import org.jellyfin.androidtv.betts.BettsBannerPicture
import org.jellyfin.androidtv.betts.BettsBannerState
import org.jellyfin.androidtv.betts.BettsHomeDecor
import org.jellyfin.androidtv.betts.BettsNewTitles
import org.jellyfin.androidtv.data.model.DataRefreshService
import org.jellyfin.androidtv.data.repository.NotificationsRepository
import org.jellyfin.androidtv.ui.InteractionTrackerViewModel
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.ui.shared.toolbar.MainToolbar
import org.jellyfin.androidtv.ui.shared.toolbar.MainToolbarActiveButton
import org.jellyfin.androidtv.util.PlaybackHelper
import org.koin.android.ext.android.inject
import org.koin.compose.koinInject
import java.time.Instant
import kotlin.math.roundToInt

class HomeFragment : Fragment() {
	private val sessionRepository by inject<SessionRepository>()
	private val serverRepository by inject<ServerRepository>()
	private val notificationRepository by inject<NotificationsRepository>()

	private val newTitles by inject<BettsNewTitles>()
	private val dataRefreshService by inject<DataRefreshService>()
	private val navigationRepository by inject<NavigationRepository>()
	private val playbackHelper by inject<PlaybackHelper>()

	// Kept here so the screen looks the same after coming back from a movie
	private val banner = BettsBannerState()
	private var bannerOpen by mutableStateOf(true)
	private var bannerLoadedAt = 0L
	private var bannerPlayback: Instant? = null

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?
	) = content {
		val scope = rememberCoroutineScope()
		val rowsFocusRequester = remember { FocusRequester() }
		val bannerFocusRequester = remember { FocusRequester() }
		var rowsSupportFragment by remember { mutableStateOf<HomeRowsFragment?>(null) }
		val focusManager = LocalFocusManager.current
		var bannerFocused by remember { mutableStateOf(false) }
		var toolbarFocused by remember { mutableStateOf(false) }

		val look = rememberBettsLook()
		val screensaver by koinInject<InteractionTrackerViewModel>().visible.collectAsState()
		LaunchedEffect(look.slide != null) { banner.showExtraSlide(look.slide != null) }

		val hasBanner = banner.count > 0
		val showBanner = hasBanner && bannerOpen
		val bannerShare by animateFloatAsState(if (showBanner) 1f else 0f, tween(BANNER_MOVE_MS), label = "BannerShare")

		LaunchedEffect(showBanner) {
			if (showBanner) bannerFocusRequester.requestFocus()
			else rowsFocusRequester.requestFocus()
		}

		// The rows take the focus whenever they finish loading, and on a slow start it can get lost on the way
		// back. While the banner is open it belongs to the banner or the toolbar, so see to it that one has it.
		LaunchedEffect(showBanner) {
			while (showBanner) {
				delay(FOCUS_CHECK_MS)
				val page = view ?: continue
				if (!page.hasWindowFocus()) continue
				val rowsHaveFocus = rowsSupportFragment?.view?.hasFocus() == true
				if (page.hasFocus() && !rowsHaveFocus && (bannerFocused || toolbarFocused)) continue
				focusManager.clearFocus(force = true)
				bannerFocusRequester.requestFocus()
			}
		}

		// Back returns to the banner first, then leaves the app as usual
		BackHandler(enabled = hasBanner && !bannerOpen) {
			rowsSupportFragment?.selectedPosition = 0
			bannerOpen = true
		}

		BettsUpdatePrompt()

		Box(Modifier.fillMaxSize()) {
			if (hasBanner) BettsBannerPicture(banner, Modifier.graphicsLayer { alpha = bannerShare })
			BettsHomeDecor(bannerShare = { bannerShare }, running = showBanner && !screensaver)

			Column {
				Box(
					modifier = Modifier
						.onFocusChanged { toolbarFocused = it.hasFocus }
						.focusProperties {
							onExit = {
								if (requestedFocusDirection == FocusDirection.Down && showBanner) bannerFocusRequester.requestFocus()
							}
						}
						.focusGroup()
				) {
					MainToolbar(MainToolbarActiveButton.Home)
				}

				Box(Modifier.fillMaxSize()) {
					if (showBanner) {
						BettsBanner(
							state = banner,
							focusRequester = bannerFocusRequester,
							active = bannerOpen && !screensaver,
							onPlay = { title ->
								val context = requireContext()
								if (title.started) playbackHelper.retrieveAndPlay(title.id, false, context)
								else playbackHelper.retrieveAndPlay(listOf(title.id), false, 0L, null, context)
							},
							onDetails = { id -> navigationRepository.navigate(Destinations.itemDetails(id)) },
							onDown = { bannerOpen = false },
							modifier = Modifier
								.graphicsLayer { alpha = bannerShare }
								.onFocusChanged { bannerFocused = it.hasFocus },
						)
					}

					// The leanback code has its own awful focus handling that doesn't work properly with Compose view inteop to
					// workaround this issue we add custom behavior that only allows focus exit when the current selected row is the
					// first one. Additionally when we do switch the focus, we reset the leanback state so it won't cause weird
					// behavior when focus is regained
					AndroidFragment<HomeRowsFragment>(
						modifier = Modifier
							// Moved instead of resized, so the rows aren't laid out again on every frame
							.offset { IntOffset(0, (BettsBannerHeight.toPx() * bannerShare).roundToInt()) }
							// The rows take the focus when they finish loading, even if the banner has it. Give it back.
							.onFocusChanged { if (it.hasFocus && showBanner) scope.launch { bannerFocusRequester.requestFocus() } }
							.focusGroup()
							.focusRequester(rowsFocusRequester)
							.focusProperties {
								onExit = {
									val isFirstRowSelected = rowsSupportFragment?.selectedPosition?.let { it <= 0 } ?: false
									if (requestedFocusDirection != FocusDirection.Up || !isFirstRowSelected) {
										if (!showBanner) cancelFocusChange()
									} else if (hasBanner) {
										// Up from the first row opens the banner, which then takes the focus
										cancelFocusChange()
										scope.launch {
											rowsSupportFragment?.selectedPosition = 0
											if (showBanner) bannerFocusRequester.requestFocus() else bannerOpen = true
										}
									} else {
										rowsSupportFragment?.selectedPosition = 0
										rowsSupportFragment?.verticalGridView?.clearFocus()
									}
								}
							}
							.fillMaxSize(),
						maxLifecycle = Lifecycle.State.RESUMED,
						onUpdate = { fragment ->
							rowsSupportFragment = fragment
						}
					)
				}
			}
		}
	}

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)

		sessionRepository.currentSession
			.flowWithLifecycle(viewLifecycleOwner.lifecycle, Lifecycle.State.STARTED)
			.map { session ->
				if (session == null) null
				else serverRepository.getServer(session.serverId)
			}
			.onEach { server ->
				notificationRepository.updateServerNotifications(server)
			}
			.launchIn(viewLifecycleOwner.lifecycleScope)

		// Look for new titles when the home screen appears and every few minutes while it's open
		viewLifecycleOwner.lifecycleScope.launch {
			viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
				while (true) {
					val age = SystemClock.elapsedRealtime() - bannerLoadedAt
					// Something was watched since, so "Play" may have to become "Resume"
					val watched = dataRefreshService.lastPlayback != bannerPlayback
					if (bannerLoadedAt == 0L || watched || age >= BettsLooks.settings.bannerRefreshMinutes * MINUTE_MS) {
						val playback = dataRefreshService.lastPlayback
						newTitles.load()?.let { titles ->
							banner.update(titles)
							bannerLoadedAt = SystemClock.elapsedRealtime()
							bannerPlayback = playback
						}
					}
					delay(BANNER_CHECK_MS)
				}
			}
		}
	}

	private companion object {
		const val BANNER_MOVE_MS = 350
		const val BANNER_CHECK_MS = 30_000L
		const val FOCUS_CHECK_MS = 250L
		const val MINUTE_MS = 60_000L
	}
}
