package org.jellyfin.androidtv.ui.startup

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.add
import androidx.fragment.app.commit
import androidx.fragment.app.replace
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.work.WorkManager
import androidx.work.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.auth.model.ConnectedState
import org.jellyfin.androidtv.auth.model.UnableToConnectState
import org.jellyfin.androidtv.auth.repository.SessionRepository
import org.jellyfin.androidtv.auth.repository.SessionRepositoryState
import org.jellyfin.androidtv.auth.repository.UserRepository
import org.jellyfin.androidtv.betts.BettsIntro
import org.jellyfin.androidtv.betts.BettsPlace
import org.jellyfin.androidtv.betts.BettsIntroView
import org.jellyfin.androidtv.betts.BettsLooks
import org.jellyfin.androidtv.betts.BettsScene
import org.jellyfin.androidtv.betts.BettsVoice
import org.jellyfin.androidtv.data.eventhandling.SocketHandler
import org.jellyfin.androidtv.databinding.ActivityStartupBinding
import org.jellyfin.androidtv.integration.LeanbackChannelWorker
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.ui.browsing.MainActivity
import org.jellyfin.androidtv.ui.itemhandling.ItemLauncherHelper
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.ui.playback.MediaManager
import org.jellyfin.androidtv.ui.startup.fragment.SelectServerFragment
import org.jellyfin.androidtv.ui.startup.fragment.ServerFragment
import org.jellyfin.androidtv.ui.startup.fragment.SplashFragment
import org.jellyfin.androidtv.ui.startup.fragment.StartupToolbarFragment
import org.jellyfin.androidtv.util.applyTheme
import org.jellyfin.androidtv.util.createBundle
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import timber.log.Timber
import java.util.UUID

class StartupActivity : FragmentActivity() {
	companion object {
		const val EXTRA_ITEM_ID = "ItemId"
		const val EXTRA_ITEM_IS_USER_VIEW = "ItemIsUserView"
		const val EXTRA_HIDE_SPLASH = "HideSplash"
		private const val COVER_MS = 3_000L
		private const val CONNECT_MS = 15_000L
	}

	private val startupViewModel: StartupViewModel by viewModel()
	private val api: ApiClient by inject()
	private val mediaManager: MediaManager by inject()
	private val sessionRepository: SessionRepository by inject()
	private val userRepository: UserRepository by inject()
	private val navigationRepository: NavigationRepository by inject()
	private val workManager: WorkManager by inject()
	private val socketListener: SocketHandler by inject()

	private val userPreferences: UserPreferences by inject()
	private val place: BettsPlace by inject()
	private var intro: BettsIntroView? = null

	/** Black until it's known which screen the startup animation belongs to. */
	private var cover: View? = null

	private lateinit var binding: ActivityStartupBinding

	private val networkPermissionsRequester = registerForActivityResult(
		ActivityResultContracts.RequestMultiplePermissions()
	) { grants ->
		val anyRejected = grants.any { !it.value }

		if (anyRejected) {
			// Permission denied, exit the app.
			Toast.makeText(this, R.string.no_network_permissions, Toast.LENGTH_LONG).show()
			finish()
		} else {
			onPermissionsGranted()
		}
	}

	override fun onCreate(savedInstanceState: Bundle?) {
		applyTheme()

		super.onCreate(savedInstanceState)

		binding = ActivityStartupBinding.inflate(layoutInflater)
		binding.background.setContent { BettsScene() }
		binding.screensaver.isVisible = false
		setContentView(binding.root)

		val hideSplash = intent.getBooleanExtra(EXTRA_HIDE_SPLASH, false)
		// Someone who asked for something in particular gets that right away
		val direct = BettsVoice.isSearch(intent.action) || intent.action == Intent.ACTION_VIEW || intent.hasExtra(EXTRA_ITEM_ID) || place.isWaiting
		if (savedInstanceState != null || hideSplash || direct) BettsIntro.skip()
		if (BettsIntro.isPending(userPreferences[UserPreferences.startupAnimation])) {
			BettsIntro.prepare(this)
			cover = View(this).apply {
				setBackgroundColor(Color.BLACK)
				addContentView(this, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
				// A server that takes long to answer shows the usual logo instead
				postDelayed(::uncover, COVER_MS)
			}
		}

		if (!hideSplash) showSplash()

		// Ensure basic permissions
		networkPermissionsRequester.launch(arrayOf(Manifest.permission.INTERNET, Manifest.permission.ACCESS_NETWORK_STATE))
	}

	override fun onResume() {
		super.onResume()

		applyTheme()
	}

	// Watches the session as well as the state. A quick sign-in goes from ready to switching and back
	// before a busy screen looks again, so the state alone can seem unchanged and the sign-in is missed.
	private fun onPermissionsGranted() = combine(sessionRepository.state, sessionRepository.currentSession, ::Pair)
		.flowWithLifecycle(lifecycle, Lifecycle.State.RESUMED)
		.filter { (state, _) -> state == SessionRepositoryState.READY }
		.map { (_, session) -> session }
		.distinctUntilChanged()
		.onEach { session ->
			if (session != null) {
				Timber.i("Found a session in the session repository, waiting for the currentUser in the application class.")

				showSplash()

				val currentUser = userRepository.currentUser.first { it != null }
				Timber.i("CurrentUser changed to ${currentUser?.id} while waiting for startup.")

				lifecycleScope.launch {
					openNextActivity()
				}
			} else {
				// Clear audio queue in case left over from last run
				mediaManager.clearAudioQueue()

				val server = startupViewModel.getLastServer()
				// Connecting takes a moment, and the animation plays in the meantime
				val connecting = if (server == null) lifecycleScope.async { connectToOwnServer() } else null
				if (connecting == null && server != null) showServer(server.id)

				if (BettsIntro.isPending(userPreferences[UserPreferences.startupAnimation])) intro = BettsIntroView.show(this, home = false, waits = connecting != null, onReady = ::uncover)
				if (intro == null) uncover()

				if (connecting != null) {
					val found = connecting.await()
					if (found != null) showServer(found) else showServerSelection()
					BettsIntro.homeIsReady()
				}
			}
		}.launchIn(lifecycleScope)

	/** A new TV goes to the server named in settings.json. Null when there is none or it can't be reached. */
	private suspend fun connectToOwnServer(): UUID? {
		val address = BettsLooks.settings.server ?: return null
		val answer = withTimeoutOrNull(CONNECT_MS) {
			startupViewModel.addServer(address).first { it is ConnectedState || it is UnableToConnectState }
		}
		if (answer !is ConnectedState) Timber.w("Unable to connect to the server in settings.json: $answer")
		return (answer as? ConnectedState)?.id
	}

	private fun uncover() {
		(cover?.parent as? ViewGroup)?.removeView(cover)
		cover = null
	}

	/** Any button skips the startup animation. */
	override fun dispatchKeyEvent(event: KeyEvent): Boolean {
		if (cover == null && !BettsIntro.running) return super.dispatchKeyEvent(event)
		if (event.action == KeyEvent.ACTION_DOWN) intro?.skip()
		return true
	}

	private suspend fun openNextActivity() {
		val itemId = when {
			intent.action == Intent.ACTION_VIEW && intent.data != null -> intent.data.toString()
			else -> intent.getStringExtra(EXTRA_ITEM_ID)
		}?.toUUIDOrNull()
		val itemIsUserView = intent.getBooleanExtra(EXTRA_ITEM_IS_USER_VIEW, false)

		Timber.i("Determining next activity (action=${intent.action}, itemId=$itemId, itemIsUserView=$itemIsUserView)")

		// Update background worker
		with(ProcessLifecycleOwner.get().lifecycleScope) {
			launch {
				// Cancel all current workers
				workManager.cancelAllWork().await()

				// Recreate periodic workers
				LeanbackChannelWorker.enqueue(workManager)
			}

			// Update WebSockets
			launch { socketListener.updateSession() }
		}

		// Create destination
		val destination = when {
			// Search is requested
			BettsVoice.isSearch(intent.action) -> Destinations.search(query = BettsVoice.queryOf(intent))
			// User view item is requested
			itemId != null && itemIsUserView -> runCatching {
				val item = withContext(Dispatchers.IO) {
					api.userLibraryApi.getItem(itemId = itemId).content
				}
				ItemLauncherHelper.getUserViewDestination(item)
			}.onFailure { throwable ->
				Timber.w(throwable, "Failed to retrieve item $itemId from server.")
			}.getOrNull()
			// Other item is requested
			itemId != null -> Destinations.itemDetails(itemId)
			// No destination requested, use default
			else -> null
		}

		// Back from a trailer in another app, without asking for anything else
		val left = place.take(sessionRepository.currentSession.value?.userId)
			?.takeIf { destination == null && itemId == null }
		val isStillThere = left != null && MainActivity.isOpen
		if (left != null) Timber.i("Going on at $left, still open: $isStillThere")
		// Still open, it stays just as it was. Otherwise it's opened again, also when Android brings back the old screen
		if (!isStillThere) {
			navigationRepository.reset(destination, true)
			place.next = left
		}

		val intent = Intent(this, MainActivity::class.java)
		// Clear navigation history
		intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_TASK_ON_HOME)
		Timber.i("Opening next activity $intent")
		startActivity(intent)
		finishAfterTransition()
	}

	// Fragment switching
	private fun showSplash() {
		// Prevent progress bar flashing
		if (supportFragmentManager.findFragmentById(R.id.content_view) is SplashFragment) return

		supportFragmentManager.commit {
			replace<SplashFragment>(R.id.content_view)
		}
	}

	private fun showServer(id: UUID) = supportFragmentManager.commit {
		replace<StartupToolbarFragment>(R.id.content_view)
		add<ServerFragment>(
			R.id.content_view, null, createBundle {
				putString(ServerFragment.ARG_SERVER_ID, id.toString())
			}
		)
	}

	private fun showServerSelection() = supportFragmentManager.commit {
		replace<StartupToolbarFragment>(R.id.content_view)
		add<SelectServerFragment>(R.id.content_view)
	}

	override fun onNewIntent(intent: Intent) {
		super.onNewIntent(intent)
		setIntent(intent)
	}
}
