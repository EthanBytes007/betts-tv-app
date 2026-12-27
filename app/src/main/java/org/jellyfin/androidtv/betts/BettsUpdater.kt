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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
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
	val release = Json.parseToJsonElement(json).jsonObject
	val apk = release.getValue("apk").jsonPrimitive.content
	require(Regex("""[\w.-]+\.apk""").matches(apk)) { "App file $apk" }
	BettsUpdate(
		versionCode = release.getValue("versionCode").jsonPrimitive.int,
		version = release.getValue("version").jsonPrimitive.content,
		notes = release["notes"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
		apkUrl = address.substringBeforeLast('/') + "/" + apk,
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
		data class Downloading(val update: BettsUpdate, val progress: Float) : State
		data class Installing(val update: BettsUpdate) : State
		data class Failed(val update: BettsUpdate, val message: String) : State
	}

	private val _state = MutableStateFlow<State>(State.Idle)
	val state = _state.asStateFlow()
	private val store = context.getSharedPreferences("betts_update", Context.MODE_PRIVATE)

	/** Looks for a newer version. After "Later" it stays quiet for a day, unless [ask] is set. */
	suspend fun check(ask: Boolean = false): BettsUpdate? = withContext(Dispatchers.IO) {
		if (_state.value !is State.Idle) return@withContext null
		val update = try {
			val address = BuildConfig.UPDATE_URL
			readUpdate(BettsGitHub.get(address, MAX_INFO_BYTES).decodeToString(), address)
		} catch (err: IOException) {
			Timber.i("No update information: ${err.message}")
			null
		}
		if (update == null || update.versionCode <= BuildConfig.VERSION_CODE) return@withContext null

		// A test build only updates when someone asks
		if (!ask && "-dev" in BuildConfig.VERSION_NAME) return@withContext update

		val quiet = store.getInt(KEY_LATER_VERSION, 0) == update.versionCode &&
			System.currentTimeMillis() - store.getLong(KEY_LATER_TIME, 0L) in 0 until QUIET_MS
		if (ask || !quiet) _state.value = State.Available(update)
		update
	}

	fun later() {
		val update = when (val state = _state.value) {
			is State.Available -> state.update
			is State.NeedsPermission -> state.update
			is State.Failed -> state.update
			else -> return
		}
		store.edit {
			putInt(KEY_LATER_VERSION, update.versionCode)
			putLong(KEY_LATER_TIME, System.currentTimeMillis())
		}
		_state.value = State.Idle
	}

	suspend fun install(update: BettsUpdate) {
		if (!context.packageManager.canInstall()) {
			_state.value = State.NeedsPermission(update)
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

	suspend fun resumeIfAllowed() {
		val state = _state.value
		if (state is State.NeedsPermission && context.packageManager.canInstall()) install(state.update)
	}

	private fun android.content.pm.PackageManager.canInstall() =
		Build.VERSION.SDK_INT < Build.VERSION_CODES.O || canRequestPackageInstalls()

	private fun download(update: BettsUpdate): File {
		val folder = File(context.cacheDir, "update").apply { deleteRecursively(); mkdirs() }
		val file = File(folder, "betts-tv.apk")
		val digest = MessageDigest.getInstance("SHA-256")
		val connection = URL(update.apkUrl).openConnection() as HttpURLConnection
		connection.connectTimeout = TIMEOUT_MS
		connection.readTimeout = TIMEOUT_MS
		connection.setRequestProperty("User-Agent", "betts-tv-app")
		try {
			if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("Answered ${connection.responseCode}")
			var total = 0L
			connection.inputStream.use { input ->
				file.outputStream().use { output ->
					val buffer = ByteArray(BUFFER)
					while (true) {
						val read = input.read(buffer)
						if (read < 0) break
						output.write(buffer, 0, read)
						digest.update(buffer, 0, read)
						total += read
						if (total > update.size) throw IOException("Larger than expected")
						_state.value = State.Downloading(update, total / update.size.toFloat())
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
				file.delete()
				_state.value = state
			}
		}
		ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)

		installer.openSession(id).use { session ->
			session.openWrite("betts-tv.apk", 0, file.length()).use { output ->
				file.inputStream().use { it.copyTo(output) }
				session.fsync(output)
			}
			// Android fills in the result, so this one has to be changeable
			val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
			val answer = PendingIntent.getBroadcast(context, id, Intent(action).setPackage(context.packageName), flags)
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
