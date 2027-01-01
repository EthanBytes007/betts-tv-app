package org.jellyfin.androidtv.ui.browsing

import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.core.graphics.drawable.toDrawable
import android.graphics.Color
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.betts.BettsIntroView
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.constant.Extras
import org.jellyfin.androidtv.betts.BettsDrawer
import org.jellyfin.androidtv.betts.BettsDrawerHost
import org.jellyfin.androidtv.ui.favorites.FavoritesFragment
import org.jellyfin.androidtv.ui.home.HomeFragment
import org.jellyfin.androidtv.ui.livetv.LiveTvGuideFragment
import org.jellyfin.androidtv.ui.playback.AudioNowPlayingFragment
import org.jellyfin.androidtv.ui.playback.CustomPlaybackOverlayFragment
import org.jellyfin.androidtv.ui.playback.nextup.NextUpFragment
import org.jellyfin.androidtv.ui.playback.stillwatching.StillWatchingFragment
import org.jellyfin.androidtv.ui.player.photo.PhotoPlayerFragment
import org.jellyfin.androidtv.ui.player.video.VideoPlayerFragment
import org.jellyfin.androidtv.ui.search.SearchFragment
import org.jellyfin.androidtv.betts.BettsIntro
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.delay
import androidx.lifecycle.repeatOnLifecycle
import org.jellyfin.androidtv.betts.BettsPlace
import org.jellyfin.androidtv.betts.BettsUpdater
import org.jellyfin.androidtv.betts.BettsVoice
import org.jellyfin.androidtv.betts.BettsLooks
import org.jellyfin.sdk.api.client.ApiClient
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.auth.repository.SessionRepository
import org.jellyfin.androidtv.auth.repository.UserRepository
import org.jellyfin.androidtv.integration.LeanbackChannelWorker
import org.jellyfin.androidtv.ui.InteractionTrackerViewModel
import org.jellyfin.androidtv.ui.background.AppBackground
import org.jellyfin.androidtv.ui.base.JellyfinTheme
import org.jellyfin.androidtv.ui.base.ProvideLocalInteractionTracker
import org.jellyfin.androidtv.ui.composable.compat.AppNavigationHost
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.ui.screensaver.InAppScreensaver
import org.jellyfin.androidtv.ui.settings.compat.MainActivitySettings
import org.jellyfin.androidtv.ui.startup.StartupActivity
import org.jellyfin.androidtv.util.applyTheme
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import timber.log.Timber
import java.lang.ref.WeakReference

class MainActivity : FragmentActivity() {
	companion object {
		private var open = WeakReference<MainActivity>(null)

		/** Whether the app is still there, behind whatever is in front of it. */
		val isOpen get() = open.get()?.let { !it.isFinishing && !it.isDestroyed } == true
	}

	private var isNew = false
	private val navigationRepository by inject<NavigationRepository>()
	private val sessionRepository by inject<SessionRepository>()
	private val userRepository by inject<UserRepository>()
	private val interactionTrackerViewModel by viewModel<InteractionTrackerViewModel>()
	private val workManager by inject<WorkManager>()
	private val api by inject<ApiClient>()
	private val updater by inject<BettsUpdater>()
	private val userPreferences by inject<UserPreferences>()
	private val place by inject<BettsPlace>()
	private var intro: BettsIntroView? = null
	private var showContent by mutableStateOf(true)

	override fun onCreate(savedInstanceState: Bundle?) {
		applyTheme()

		super.onCreate(savedInstanceState)

		if (!validateAuthentication()) return

		BettsDrawer.close()
		val here = WeakReference(this)
		open = here
		isNew = savedInstanceState == null
		BettsDrawer.page = { here.get()?.menuPlace() }

		interactionTrackerViewModel.keepScreenOn.flowWithLifecycle(lifecycle, Lifecycle.State.RESUMED)
			.onEach { keepScreenOn ->
				if (keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
				else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
			}.launchIn(lifecycleScope)

		if (savedInstanceState == null && navigationRepository.canGoBack) navigationRepository.reset(clearHistory = true)

		navigationRepository.currentAction
			.flowWithLifecycle(lifecycle, Lifecycle.State.STARTED)
			.onEach {
				interactionTrackerViewModel.notifyInteraction(canCancel = false, userInitiated = false)
			}.launchIn(lifecycleScope)

		// Follow changes to the look and offer new versions of the app
		lifecycleScope.launch {
			repeatOnLifecycle(Lifecycle.State.STARTED) {
				// A new version can wait until the startup animation is over
				snapshotFlow { BettsIntro.running }.first { !it }
				while (true) {
					BettsLooks.refresh(api)
					updater.check()
					delay(1.hours)
				}
			}
		}

		val showIntro = savedInstanceState == null && BettsIntro.isPending(userPreferences[UserPreferences.startupAnimation])
		if (showIntro) {
			showContent = false
			window.setBackgroundDrawable(Color.BLACK.toDrawable())
		}

		setContent {
			if (showContent) JellyfinTheme {
				ProvideLocalInteractionTracker(
					interactionTracker = { interactionTrackerViewModel.notifyInteraction(false, userInitiated = true) }
				) {
					AppBackground()
					AppNavigationHost(
						navigationRepository = navigationRepository,
					)
					InAppScreensaver()
					MainActivitySettings()
					BettsDrawerHost()
				}
			}
		}

		// After the content, which would take its place otherwise
		if (showIntro) {
			intro = BettsIntroView.show(this, home = true) { showContent = true }
			if (intro == null) showContent = true
		}
	}

	override fun onResume() {
		super.onResume()

		if (!validateAuthentication()) return
		// Back, without having to start again
		place.clear()
		// A screen that was still there already shows it
		if (isNew) place.next?.let { navigationRepository.navigateFromHome(Destinations.itemDetails(it)) }
		place.next = null
		isNew = false

		applyTheme()

		interactionTrackerViewModel.activityPaused = false
	}

	private fun validateAuthentication(): Boolean {
		if (sessionRepository.currentSession.value == null || userRepository.currentUser.value == null) {
			Timber.w("Activity ${this::class.qualifiedName} started without a session, bouncing to StartupActivity")
			startActivity(Intent(this, StartupActivity::class.java))
			finish()
			return false
		}

		return true
	}

	override fun onPause() {
		super.onPause()

		interactionTrackerViewModel.activityPaused = true
	}

	override fun onStop() {
		super.onStop()

		workManager.enqueue(OneTimeWorkRequestBuilder<LeanbackChannelWorker>().build())

		lifecycleScope.launch(Dispatchers.IO) {
			Timber.i("MainActivity stopped")
			sessionRepository.restoreSession(destroyOnly = true)
		}
	}

	/** Any button skips the startup animation. */
	override fun dispatchKeyEvent(event: KeyEvent): Boolean {
		BettsDrawer.watch(event)
		if (!BettsIntro.running) return super.dispatchKeyEvent(event)
		if (event.action == KeyEvent.ACTION_DOWN) intro?.skip()
		return true
	}

	// Forward key events to fragments

	private fun Fragment.onKeyEvent(keyCode: Int, event: KeyEvent?): Boolean {
		var result = childFragmentManager.fragments.any { it.onKeyEvent(keyCode, event) }
		if (!result && this is View.OnKeyListener) result = onKey(currentFocus, keyCode, event)
		return result
	}

	private fun onKeyEvent(keyCode: Int, event: KeyEvent?): Boolean = supportFragmentManager.fragments
		.any { it.onKeyEvent(keyCode, event) }

	override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean =
		onKeyEvent(keyCode, event) || openMenuFromEdge(keyCode) || searchByVoice(keyCode, event) || super.onKeyDown(keyCode, event)

	/** The remote's voice button searches, except while something plays. */
	private fun searchByVoice(keyCode: Int, event: KeyEvent?): Boolean {
		if (!BettsVoice.isVoiceKey(keyCode)) return false
		val place = menuPlace() ?: return false
		if (event?.repeatCount != 0) return true
		Timber.i("The voice button was pressed")
		BettsVoice.asked = true
		if (place != BettsDrawer.SEARCH) navigationRepository.navigate(Destinations.search())
		return true
	}

	/** Left opens the menu once there is nothing further to the left. */
	private fun openMenuFromEdge(keyCode: Int): Boolean {
		if (keyCode != KeyEvent.KEYCODE_DPAD_LEFT) return false
		val focused = currentFocus ?: return false
		val next = focused.focusSearch(View.FOCUS_LEFT)
		return (next == null || next == focused) && BettsDrawer.openFromEdge()
	}

	/** What the menu should mark as the current page, or null where it stays closed. */
	private fun menuPlace(): String? = when (val page = supportFragmentManager.findFragmentById(R.id.container)) {
		is HomeFragment -> BettsDrawer.HOME
		is FavoritesFragment -> BettsDrawer.FAVORITES
		is SearchFragment -> BettsDrawer.SEARCH
		is CustomPlaybackOverlayFragment, is VideoPlayerFragment, is PhotoPlayerFragment, is AudioNowPlayingFragment,
		is LiveTvGuideFragment, is NextUpFragment, is StillWatchingFragment, null -> null
		else -> page.arguments?.getString(Extras.Folder).orEmpty().ifEmpty { "page" }
	}

	override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean =
		onKeyEvent(keyCode, event) || super.onKeyUp(keyCode, event)

	override fun onKeyLongPress(keyCode: Int, event: KeyEvent?): Boolean =
		onKeyEvent(keyCode, event) || super.onKeyUp(keyCode, event)
}
