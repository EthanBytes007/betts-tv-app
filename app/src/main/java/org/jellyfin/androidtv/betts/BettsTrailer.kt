package org.jellyfin.androidtv.betts

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import org.jellyfin.androidtv.ui.itemdetail.FullDetailsFragment
import org.jellyfin.androidtv.ui.itemdetail.openTrailerOutside
import timber.log.Timber

/** The id in any of the addresses that YouTube uses for a video. */
fun youtubeId(address: String): String? {
	val match = Regex("""^https?://(?:[\w-]+\.)*(?:youtube(?:-nocookie)?\.com/(?:watch\?(?:[^#]*&)?v=|embed/|v/|shorts/)|youtu\.be/)([\w-]{11})(?![\w-])""", RegexOption.IGNORE_CASE)
	return match.find(address.trim())?.groupValues?.get(1)
}

/**
 * Plays a trailer from YouTube on top of the title's page, in YouTube's own player. Not every video may be played
 * outside of YouTube. Then the next trailer gets a turn, and after the last one the YouTube app.
 */
class BettsTrailer : DialogFragment() {
	private val handler = Handler(Looper.getMainLooper())
	private val ids get() = requireArguments().getStringArrayList(ARG_IDS).orEmpty()
	private var web: WebView? = null
	private var index = 0
	private var hasPlayed = false
	private var isPlaying = false
	private val giveUp = Runnable { failed("nothing came") }

	override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
		Dialog(requireContext(), android.R.style.Theme_Black_NoTitleBar_Fullscreen).apply {
			window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
			setOnKeyListener { _, code, event -> onKey(code, event) }
		}

	@SuppressLint("SetJavaScriptEnabled")
	override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
		// Android's web view can be missing, or just be busy with an update
		val view = runCatching { WebView(requireContext()) }.onFailure { Timber.w(it, "No web view for the trailer") }.getOrNull()
		if (view == null) {
			handler.post { outside() }
			return View(requireContext())
		}
		web = view
		view.setBackgroundColor(Color.BLACK)
		view.isFocusable = false
		view.settings.javaScriptEnabled = true
		view.settings.domStorageEnabled = true
		view.settings.mediaPlaybackRequiresUserGesture = false
		view.settings.allowFileAccess = false
		view.settings.allowContentAccess = false
		view.addJavascriptInterface(Listener(), "betts")
		view.webViewClient = object : WebViewClient() {
			// The player stays where it is, whatever it links to
			override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.isForMainFrame

			override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
				Timber.w("The web view of the trailer stopped")
				handler.post { if (web === view) outside() }
				return true
			}
		}
		load()
		return view
	}

	private fun load() {
		val id = ids.getOrNull(index) ?: return outside()
		hasPlayed = false
		isPlaying = false
		handler.removeCallbacks(giveUp)
		handler.postDelayed(giveUp, START_MS)
		// YouTube wants to know which app this is, as an address made of the app's id
		val origin = "https://${requireContext().packageName}"
		web?.loadDataWithBaseURL("$origin/", page(id, origin), "text/html", "utf-8", null)
	}

	private fun failed(why: String) {
		if (web == null) return
		Timber.i("Trailer ${index + 1} of ${ids.size} doesn't play here: $why")
		index++
		load()
	}

	private fun outside() {
		handler.removeCallbacks(giveUp)
		val page = parentFragment as? FullDetailsFragment
		dismissAllowingStateLoss()
		if (page?.isResumed == true) page.openTrailerOutside()
	}

	/** Called by the page below, on a thread of the web view. */
	private inner class Listener {
		@JavascriptInterface
		fun state(state: Int) {
			handler.post {
				if (web == null) return@post
				isPlaying = state == PLAYING
				if (isPlaying && !hasPlayed) {
					hasPlayed = true
					handler.removeCallbacks(giveUp)
					Timber.i("Trailer plays")
				}
				if (state == ENDED && hasPlayed) dismissAllowingStateLoss()
			}
		}

		@JavascriptInterface
		fun error(code: Int) {
			handler.post { failed("YouTube says $code") }
		}
	}

	private fun onKey(code: Int, event: KeyEvent): Boolean {
		val isDown = event.action == KeyEvent.ACTION_DOWN
		when (code) {
			KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ->
				if (isDown && event.repeatCount == 0) run(if (isPlaying) "pauseVideo()" else "playVideo()")
			KeyEvent.KEYCODE_MEDIA_PLAY -> if (isDown) run("playVideo()")
			KeyEvent.KEYCODE_MEDIA_PAUSE -> if (isDown) run("pauseVideo()")
			KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> if (isDown) run("seekTo(Math.max(0, p.getCurrentTime() - $SKIP_SECONDS), true)")
			KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> if (isDown) run("seekTo(p.getCurrentTime() + $SKIP_SECONDS, true)")
			KeyEvent.KEYCODE_MEDIA_STOP -> if (isDown) dismissAllowingStateLoss()
			else -> return false
		}
		return true
	}

	private fun run(what: String) {
		web?.evaluateJavascript("if (window.p && p.playVideo) p.$what", null)
	}

	override fun onPause() {
		run("pauseVideo()")
		web?.onPause()
		handler.removeCallbacks(giveUp)
		super.onPause()
	}

	override fun onResume() {
		super.onResume()
		web?.onResume()
		if (web != null && !hasPlayed) handler.postDelayed(giveUp, START_MS)
	}

	override fun onDestroyView() {
		handler.removeCallbacksAndMessages(null)
		val view = web
		web = null
		super.onDestroyView()
		(view?.parent as? ViewGroup)?.removeView(view)
		view?.destroy()
	}

	companion object {
		private const val TAG = "betts_trailer"
		private const val ARG_IDS = "ids"
		private const val START_MS = 15_000L
		private const val SKIP_SECONDS = 10
		private const val ENDED = 0
		private const val PLAYING = 1

		fun isSupported(context: Context) = context.packageManager.hasSystemFeature(PackageManager.FEATURE_WEBVIEW)

		fun show(page: FullDetailsFragment, ids: List<String>) {
			if (page.childFragmentManager.isStateSaved || page.childFragmentManager.findFragmentByTag(TAG) != null) return
			BettsTrailer().apply { arguments = bundleOf(ARG_IDS to ArrayList(ids)) }.show(page.childFragmentManager, TAG)
		}

		private fun page(id: String, origin: String) = """
			<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width, initial-scale=1">
			<meta name="referrer" content="strict-origin-when-cross-origin">
			<style>html, body, #p { margin: 0; width: 100%; height: 100%; background: #000; border: 0; overflow: hidden }</style></head>
			<body><div id="p"></div><script>
			var p;
			function onYouTubeIframeAPIReady() {
				p = new YT.Player('p', { width: '100%', height: '100%', videoId: '$id',
					playerVars: { autoplay: 1, playsinline: 1, rel: 0, fs: 0, disablekb: 1, iv_load_policy: 3, origin: '$origin' },
					events: {
						onReady: function () { p.playVideo() },
						onStateChange: function (e) { betts.state(e.data) },
						onError: function (e) { betts.error(e.data) }
					} });
			}
			</script><script src="https://www.youtube.com/iframe_api" onerror="betts.error(-1)"></script></body></html>
		""".trimIndent()
	}
}
