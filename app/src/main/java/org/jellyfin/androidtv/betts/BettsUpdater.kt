package org.jellyfin.androidtv.betts

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.jellyfin.androidtv.BuildConfig
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class BettsUpdate(val versionCode: Int, val version: String, val notes: String?, val apkUrl: String, val sha256: String, val size: Long)

/** Reads version.json from a release. The app file always sits next to it, never at an address the file names. */
fun readUpdate(json: String, address: String): BettsUpdate? = try {
	readUpdate(Json.parseToJsonElement(json).jsonObject, address.substringBeforeLast('/') + "/")
} catch (_: IllegalArgumentException) {
	null
}

/** The newest beta, and the normal version made to be installed over it. Null when the file has a mistake in it. */
class BettsBeta(val beta: BettsUpdate?, val wayBack: BettsUpdate?)

/** Reads beta.json. It names releases, and [releases] is where those are. */
fun readBeta(json: String, releases: String): BettsBeta? = try {
	val file = Json.parseToJsonElement(json).jsonObject
	fun read(name: String) = file[name]?.jsonObject?.let { entry ->
		val tag = entry.getValue("tag").jsonPrimitive.content
		require(Regex("""v[\w.-]+""").matches(tag)) { "Release $tag" }
		readUpdate(entry, "$releases$tag/")
	}
	BettsBeta(read("beta"), read("normal"))
} catch (_: IllegalArgumentException) {
	null
} catch (_: NoSuchElementException) {
	null
}

private fun readUpdate(release: JsonObject, folder: String): BettsUpdate? = try {
	val apk = release.getValue("apk").jsonPrimitive.content
	require(Regex("""[\w.-]+\.apk""").matches(apk)) { "App file $apk" }
	BettsUpdate(
		versionCode = release.getValue("versionCode").jsonPrimitive.int,
		version = release.getValue("version").jsonPrimitive.content,
		notes = release["notes"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
		apkUrl = folder + apk,
		sha256 = release.getValue("sha256").jsonPrimitive.content.lowercase(),
		size = release.getValue("size").jsonPrimitive.long,
	)
} catch (_: IllegalArgumentException) {
	null
} catch (_: NoSuchElementException) {
	null
}

/**
 * Offers newer versions of the app from its GitHub releases. Android itself refuses an update that
 * isn't signed with the same key as the app that is installed.
 */
class BettsUpdater(private val context: Context) {
	sealed interface State {
		data object Idle : State
		data class Available(val update: BettsUpdate) : State

		/** Android needs to be told once that this app may install updates. */
		data class NeedsPermission(val update: BettsUpdate) : State

		/** Asks once whether the app may open again by itself afterwards. */
		data class OffersReopen(val update: BettsUpdate) : State
		data class Downloading(val update: BettsUpdate, val progress: Float) : State
		data class Installing(val update: BettsUpdate) : State
		data class Failed(val update: BettsUpdate, val message: String) : State
	}

	sealed interface Answer {
		data object Newest : Answer
		data object NoAnswer : Answer
		data class Newer(val update: BettsUpdate) : Answer
	}

	// Its own, so leaving the home screen doesn't stop an update halfway
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
	private var job: Job? = null
	private val folder = File(context.cacheDir, "update")

	private val reopen = BettsReopen(context)
	val opensAgain get() = reopen.allowed

	private val _state = MutableStateFlow<State>(State.Idle)
	val state = _state.asStateFlow()
	private val store = context.getSharedPreferences("betts_update", Context.MODE_PRIVATE)

	/** Looks for the version this TV should have. After "Later" it stays quiet for a day, unless [ask] is set. */
	suspend fun check(ask: Boolean = false): Answer = withContext(Dispatchers.IO) {
		val before = _state.value
		if (before is State.Downloading || before is State.Installing) return@withContext Answer.Newer(requireNotNull(before.update))
		// What an earlier update left behind
		folder.deleteRecursively()

		val installed = BettsChannel.installed
		val wantsBeta = BettsChannel.beta
		val normal = get(BuildConfig.UPDATE_URL)?.let { readUpdate(it, BuildConfig.UPDATE_URL) }
		val needsBeta = wantsBeta || installed.isBeta
		val early = if (needsBeta) get(BuildConfig.BETA_URL)?.let { readBeta(it, BuildConfig.RELEASES_URL) } else null

		val update = chooseUpdate(installed, BuildConfig.VERSION_CODE, wantsBeta, normal, early?.beta, early?.wayBack)
		if (update == null) {
			if (normal == null || needsBeta && early == null) return@withContext Answer.NoAnswer
			// An offer from before beta updates were turned on or off
			_state.compareAndSet(before, State.Idle)
			return@withContext Answer.Newest
		}

		// A test build only updates when someone asks
		if (!ask && "-dev" in BuildConfig.VERSION_NAME) return@withContext Answer.Newer(update)

		val quiet = store.getInt(KEY_LATER_VERSION, 0) == update.versionCode &&
			System.currentTimeMillis() - store.getLong(KEY_LATER_TIME, 0L) in 0 until QUIET_MS
		// A newer version takes the place of an offer that is still waiting
		if (if (before is State.Idle) ask || !quiet else before.update != update) _state.compareAndSet(before, State.Available(update))
		Answer.Newer(update)
	}

	private fun get(address: String): String? = try {
		BettsGitHub.get(address, MAX_INFO_BYTES).decodeToString()
	} catch (err: IOException) {
		Timber.i("No update information: ${err.message}")
		null
	}

	fun later() {
		// Android has the file by now and asks its own question, so there's nothing left to stop
		val update = _state.value.update ?: return
		job?.cancel()
		store.edit {
			putInt(KEY_LATER_VERSION, update.versionCode)
			putLong(KEY_LATER_TIME, System.currentTimeMillis())
		}
		_state.value = State.Idle
	}

	private val State.update
		get() = when (this) {
			State.Idle -> null
			is State.Available -> update
			is State.NeedsPermission -> update
			is State.OffersReopen -> update
			is State.Downloading -> update
			is State.Installing -> update
			is State.Failed -> update
		}

	fun install(update: BettsUpdate) {
		if (job?.isActive == true) return
		job = scope.launch { run(update) }
	}

	private suspend fun run(update: BettsUpdate) {
		if (!context.packageManager.canInstall()) {
			_state.value = State.NeedsPermission(update)
			return
		}
		if (reopen.shouldAsk) {
			_state.value = State.OffersReopen(update)
			return
		}

		try {
			_state.value = State.Downloading(update, 0f)
			val file = withContext(Dispatchers.IO) { download(update) }
			_state.value = State.Installing(update)
			withContext(Dispatchers.IO) { hand(file, update) }
		} catch (err: IOException) {
			Timber.w(err, "Unable to update")
			_state.value = State.Failed(update, "The download didn't finish. Check the TV's internet connection and try again.")
		} catch (err: SecurityException) {
			Timber.w(err, "Android refused the update")
			_state.value = State.Failed(update, "This TV doesn't allow apps to update themselves.")
		} catch (err: IllegalStateException) {
			// Stopping a download ends up here too, and isn't a mistake
			if (err is CancellationException) throw err
			Timber.w(err, "Android refused the update")
			_state.value = State.Failed(update, "Android couldn't start the update. Restart the TV and try again.")
		}
	}

	/** Opens the setting that lets this app install updates. */
	fun openPermission(): Boolean {
		val choices = listOf(
			Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
			Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES),
			Intent(Settings.ACTION_SECURITY_SETTINGS),
			Intent(Settings.ACTION_SETTINGS),
		)
		return choices.any { intent ->
			runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
		}
	}

	/** The answer to [State.OffersReopen]. The update goes on either way, after the setting has been closed. */
	fun answerReopen(yes: Boolean) {
		val update = (_state.value as? State.OffersReopen)?.update ?: return
		reopen.asked()
		if (!yes || !reopen.openSetting()) install(update)
	}

	fun resumeIfAllowed() {
		val state = _state.value
		if (state is State.NeedsPermission && context.packageManager.canInstall()) install(state.update)
		if (state is State.OffersReopen && !reopen.shouldAsk) install(state.update)
	}

	private fun android.content.pm.PackageManager.canInstall() =
		Build.VERSION.SDK_INT < Build.VERSION_CODES.O || canRequestPackageInstalls()

	private suspend fun download(update: BettsUpdate): File {
		folder.deleteRecursively()
		folder.mkdirs()
		val file = File(folder, "betts-tv.apk")
		val digest = MessageDigest.getInstance("SHA-256")
		val connection = URL(update.apkUrl).openConnection() as HttpURLConnection
		connection.connectTimeout = TIMEOUT_MS
		connection.readTimeout = TIMEOUT_MS
		connection.setRequestProperty("User-Agent", "betts-tv-app")
		try {
			if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("Answered ${connection.responseCode}")
			var total = 0L
			var shown = 0
			connection.inputStream.use { input ->
				file.outputStream().use { output ->
					val buffer = ByteArray(BUFFER)
					while (true) {
						currentCoroutineContext().ensureActive()
						val read = input.read(buffer)
						if (read < 0) break
						output.write(buffer, 0, read)
						digest.update(buffer, 0, read)
						total += read
						if (total > update.size) throw IOException("Larger than expected")
						val percent = (total * 100 / update.size).toInt()
						if (percent != shown) {
							shown = percent
							_state.value = State.Downloading(update, percent / 100f)
						}
					}
				}
			}
		} finally {
			connection.disconnect()
		}
		if (digest.digest().joinToString("") { "%02x".format(it) } != update.sha256) throw IOException("The file isn't the one that was published")
		return file
	}

	/** Hands the file to Android, which asks the person before it installs anything. */
	private fun hand(file: File, update: BettsUpdate) {
		val installer = context.packageManager.packageInstaller
		val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
			setAppPackageName(context.packageName)
			setSize(file.length())
		}
		val id = installer.createSession(params)
		val action = "${context.packageName}.UPDATE_STATUS"

		val receiver = object : BroadcastReceiver() {
			override fun onReceive(receiverContext: Context, intent: Intent) {
				when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
					PackageInstaller.STATUS_PENDING_USER_ACTION -> {
						val question = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
						if (question != null) context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
					}

					PackageInstaller.STATUS_SUCCESS -> finish(State.Idle)
					PackageInstaller.STATUS_FAILURE_ABORTED -> finish(State.Available(update))
					PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
						finish(State.Failed(update, "Android wouldn't install this over the current version. Uninstall Betts.TV, then install it again."))

					else -> {
						Timber.w("Update failed: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
						finish(State.Failed(update, "Android couldn't install the update. Check that the TV has free space and try again."))
					}
				}
			}

			private fun finish(state: State) {
				context.unregisterReceiver(this)
				reopen.cancel()
				file.delete()
				// Back may have closed the message already
				if (_state.value !is State.Idle) _state.value = state
			}
		}
		ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)

		try {
			send(installer, id, file, action)
		} catch (@Suppress("TooGenericExceptionCaught") err: Exception) {
			context.unregisterReceiver(receiver)
			runCatching { installer.abandonSession(id) }
			throw err
		}
	}

	private fun send(installer: PackageInstaller, id: Int, file: File, action: String) {
		installer.openSession(id).use { session ->
			session.openWrite("betts-tv.apk", 0, file.length()).use { output ->
				file.inputStream().use { it.copyTo(output) }
				session.fsync(output)
			}
			// Android fills in the result, so this one has to be changeable
			val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
			val answer = PendingIntent.getBroadcast(context, id, Intent(action).setPackage(context.packageName), flags)
			reopen.expect()
			session.commit(answer.intentSender)
		}
	}

	private companion object {
		const val KEY_LATER_VERSION = "later_version"
		const val KEY_LATER_TIME = "later_time"
		const val QUIET_MS = 86_400_000L
		const val TIMEOUT_MS = 20_000
		const val MAX_INFO_BYTES = 20_000L
		const val BUFFER = 65_536
	}
}
