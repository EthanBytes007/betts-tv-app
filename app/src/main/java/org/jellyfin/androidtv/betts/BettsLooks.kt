package org.jellyfin.androidtv.betts

import android.content.Context
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.LruCache
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.jellyfin.androidtv.BuildConfig
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.extensions.brandingApi
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Keeps the looks up to date. They come from the betts-tv-theme repository on GitHub. The last good
 * copy is kept on the TV, and the app comes with one for its very first start.
 */
object BettsLooks {
	private const val STORE = "betts_look"
	private const val KEY_COLORS = "colors"
	private const val KEY_VERSION = "version"
	private const val KEY_PICKED = "picked"
	private const val EVERYDAY_FOLDER = "tv/everyday/"
	private const val DATE_CHECK_MS = 60_000L
	private const val PICTURE_BYTES = 12 * 1024 * 1024
	private const val KEEP_BYTES = 3 * 1024 * 1024
	private const val CHECK_AGAIN_MS = 300_000L
	private const val SETTINGS_WAIT_MS = 2_000L
	private const val SETTINGS_STEP_MS = 10L

	private lateinit var root: File
	private lateinit var bundled: BettsFiles
	@Volatile
	private lateinit var files: BettsFiles
	private val refreshing = Mutex()

	private var catalog by mutableStateOf<BettsCatalog?>(null)

	/** Colors set in the server's Custom CSS. They win over the everyday look's own. */
	private var serverColors by mutableStateOf(emptyMap<String, String>())

	/** The everyday look with the server's colors in it. */
	private val everyday by derivedStateOf { catalog?.everyday?.let { it.copy(colors = it.colors.with(serverColors)) } }

	/** Pictures that were used lately, so opening a page doesn't read them again. Counted in bytes. */
	private val pictures = object : LruCache<String, ImageBitmap>(PICTURE_BYTES) {
		override fun sizeOf(key: String, value: ImageBitmap) = value.asAndroidBitmap().allocationByteCount
	}
	@Volatile
	private var checkedAt = 0L

	/** The look picked by hand, or null to follow the calendar. */
	var picked by mutableStateOf<String?>(null)
		private set

	private var today by mutableStateOf(LocalDate.now())
	private lateinit var store: SharedPreferences
	private val clock = CoroutineScope(SupervisorJob() + Dispatchers.Main)

	/** Every look there is, in the order of the list on GitHub with the everyday one first. */
	val all: List<BettsLook> get() = catalog?.let { listOf(it.everyday) + it.seasons }.orEmpty()

	/** The look the calendar would choose. */
	val scheduled: BettsLook? get() = catalog?.on(today)

	val settings get() = catalog?.settings ?: BettsSettings()

	/** The settings, also when the app is only just starting and hasn't read them yet. */
	suspend fun awaitSettings(): BettsSettings {
		withTimeoutOrNull(SETTINGS_WAIT_MS) { while (catalog == null) delay(SETTINGS_STEP_MS) }
		return settings
	}

	/** For the screens written in Java. */
	val progressColor: Int get() = colors.lamp.toArgb()

	val colors get() = if (catalog == null) BettsPalette.PLAIN else now().colors

	private val current by derivedStateOf {
		val catalog = requireNotNull(catalog) { "The looks haven't been read yet" }
		val look = catalog.all.firstOrNull { it.id == picked } ?: catalog.on(today)
		if (look.dates == null) everyday ?: look else look
	}

	/** The look on show. Screens that read it are drawn again when it changes. */
	fun now(): BettsLook = current

	/** Changes the look on this TV until someone changes it back. Null follows the calendar again. */
	fun pick(id: String?) {
		picked = id
		store.edit { putString(KEY_PICKED, id) }
	}

	/** Steps through the looks from the sign-in screen. Forgotten when the app closes. */
	fun showNextPreview() {
		val all = catalog?.all ?: return
		val current = all.indexOfFirst { it.id == picked }
		picked = all.getOrNull(current + 1)?.id
	}

	/** Moves on to the next look at midnight. Looks now and then too, in case the clock was set. */
	private fun followCalendar() {
		clock.launch {
			while (true) {
				today = LocalDate.now()
				val left = Duration.between(LocalDateTime.now(), LocalDate.now().plusDays(1).atStartOfDay()).toMillis()
				delay((left + 50L).coerceIn(50L, DATE_CHECK_MS))
			}
		}
	}

	/** Reads the newest copy that is on the TV. Call before anything is drawn. */
	fun restore(context: Context) {
		root = File(context.filesDir, "looks")
		bundled = AssetFiles(context)
		store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
		serverColors = cssColors(store.getString(KEY_COLORS, null).orEmpty())
		picked = store.getString(KEY_PICKED, null)

		val version = store.getString(KEY_VERSION, null)
		val saved = version?.let { FolderFiles(File(root, it), it) }
		val savedCatalog = saved?.let {
			try {
				// Its pictures were checked when it was downloaded
				BettsCatalog.read(it, check = false)
			} catch (err: IllegalArgumentException) {
				Timber.w(err, "The saved look can't be read, using the one that came with the app")
				null
			} catch (err: IOException) {
				Timber.w(err, "The saved look can't be read, using the one that came with the app")
				null
			}
		}
		files = if (saved != null && savedCatalog != null) saved else bundled
		catalog = savedCatalog ?: BettsCatalog.read(bundled, check = false)

		followCalendar()

		// Older copies aren't needed any more
		root.listFiles()?.filter { it.name != version && it.name != BettsGitHub.NEW }?.forEach { it.deleteRecursively() }
	}

	fun picture(look: BettsLook, name: String): ImageBitmap? {
		val current = files
		val source = if (look.version == current.version) current else bundled
		val key = "${source.version}/${look.folder}$name"
		pictures[key]?.let { return it }
		return try {
			source.open(look.folder + name)?.use(BitmapFactory::decodeStream)
				?.apply { prepareToDraw() }
				?.asImageBitmap()
				// The big ones are only for sign-in and special slides, and take too much room to keep
				?.also { if (it.asAndroidBitmap().allocationByteCount <= KEEP_BYTES) pictures.put(key, it) }
		} catch (err: IOException) {
			Timber.w(err, "Unable to read picture $name")
			null
		}
	}

	/** A file of the startup animation: the look's own, or else the everyday look's. */
	fun introFile(name: String): ByteArray? = try {
		val source = if (now().version == files.version) files else bundled
		(source.open(now().folder + name) ?: source.open(EVERYDAY_FOLDER + name) ?: bundled.open(EVERYDAY_FOLDER + name))?.use { it.readBytes() }
			.also { Timber.i("$name for ${now().folder}: ${it?.contentHashCode()}") }
	} catch (err: IOException) {
		Timber.w(err, "Unable to read $name")
		null
	}

	/** What the startup animation is drawn from, or null when it can't be read. */
	fun introArt(): BettsIntroArt? {
		val art = introFile("intro.json")?.let { BettsIntroArt.read(it.decodeToString()) } ?: return null
		val extras = introFile("intro-extras.json")?.let { BettsIntroExtras.read(it.decodeToString(), ::introFile) }
		return if (extras == null) art else art.with(extras)
	}

	/** Lets go of the pictures when the TV is short on memory. The ones on screen stay. */
	fun forgetPictures() = pictures.evictAll()

	/** A picture every look can use: its own if it has one, or else the everyday look's. */
	fun sharedPicture(look: BettsLook, name: String): ImageBitmap? =
		picture(look, name) ?: catalog?.all?.firstOrNull { it.dates == null }?.let { picture(it, name) }

	/** Beta updates come with their own looks, so the next [refresh] shouldn't wait. */
	fun channelChanged() {
		checkedAt = 0L
	}

	/** Looks for changes on the server and on GitHub. Anything that goes wrong leaves the current look alone. */
	suspend fun refresh(api: ApiClient) = withContext(Dispatchers.IO) {
		refreshing.withLock {
			// Going in and out of the app shouldn't ask every time. GitHub limits how often a home may.
			val now = SystemClock.elapsedRealtime()
			if (checkedAt != 0L && now - checkedAt < CHECK_AGAIN_MS) return@withLock
			checkedAt = now

			try {
				val colors = cssColors(api.brandingApi.getBrandingOptions().content.customCss.orEmpty())
				// Kept as the short list of settings instead of the whole theme
				store.edit { putString(KEY_COLORS, colors.entries.joinToString("\n") { (name, value) -> "--tv-$name: $value;" }) }
				serverColors = colors
			} catch (err: ApiClientException) {
				Timber.w(err, "Unable to read the theme colors from the server")
			}

			try {
				val new = BettsGitHub.fetch(root, listOf(files, bundled), files.version, BettsChannel.branch)
				if (new != null) {
					val read = BettsCatalog.read(new)
					files = new
					catalog = read
					store.edit { putString(KEY_VERSION, new.version) }
					Timber.i("Now using look ${new.version}")
				}
			} catch (err: IOException) {
				Timber.w(err, "Unable to get the looks from GitHub")
			} catch (err: IllegalArgumentException) {
				Timber.w(err, "The look on GitHub has a mistake in it, keeping the current one")
			} catch (err: NoSuchElementException) {
				Timber.w(err, "GitHub's list of files is missing something, keeping the current look")
			}
		}
	}
}

private class AssetFiles(private val context: Context) : BettsFiles {
	override val version = "bundled"
	override fun open(path: String) = try {
		context.assets.open("look/$path")
	} catch (_: IOException) {
		null
	}
}

class FolderFiles(private val folder: File, override val version: String) : BettsFiles {
	override fun open(path: String) = File(folder, path).takeIf { it.isFile }?.inputStream()
}

/** Downloads the look files that changed. GitHub's own checksums tell which ones, and prove they arrived intact. */
object BettsGitHub {
	private const val TIMEOUT_MS = 10_000

	/** Folder where a new copy is put together. */
	const val NEW = "new"
	private const val MAX_FILE_BYTES = 3_000_000L
	private const val MAX_TOTAL_BYTES = 40_000_000L
	private val LOOK_FILE = Regex("""seasons\.json|settings\.json|(tv|seasons/[\w-]+/tv)/([\w-]+/)?[\w-]+\.(json|webp|png|jpg|wav)""")

	/** A complete new copy, or null when [current] is already the newest. */
	fun fetch(root: File, known: List<BettsFiles>, current: String, branch: String): BettsFiles? {
		val address = BuildConfig.LOOK_FILES_URL.replace("{branch}", branch)
		val list = Json.parseToJsonElement(get(BuildConfig.LOOK_LIST_URL.replace("{branch}", branch), MAX_FILE_BYTES).decodeToString()).jsonObject
		val version = list["sha"]?.jsonPrimitive?.content.orEmpty()
		require(version.isNotEmpty() && version.all { it.isLetterOrDigit() }) { "Version $version" }
		if (version == current) return null

		val wanted = list["tree"]?.jsonArray.orEmpty().map { it.jsonObject }
			.filter { it["type"]?.jsonPrimitive?.content == "blob" && LOOK_FILE.matches(it["path"]?.jsonPrimitive?.content.orEmpty()) }
		require(wanted.sumOf { it["size"]?.jsonPrimitive?.long ?: 0L } < MAX_TOTAL_BYTES) { "The looks are too large" }

		// Put together to one side, so a dropped connection never leaves half a look
		val staging = File(root, NEW)
		// What an earlier try already got doesn't have to be fetched again
		val sources = known + FolderFiles(staging, NEW)
		val paths = wanted.map { it.getValue("path").jsonPrimitive.content }.toSet()
		staging.walkBottomUp().filter { it.isFile && it.relativeTo(staging).invariantSeparatorsPath !in paths }.forEach { it.delete() }
		for (entry in wanted) {
			val path = entry.getValue("path").jsonPrimitive.content
			val checksum = entry.getValue("sha").jsonPrimitive.content
			val data = sources.firstNotNullOfOrNull { files ->
				files.open(path)?.use { it.readBytes() }?.takeIf { gitChecksum(it) == checksum }
			} ?: get(address + path, MAX_FILE_BYTES).also {
				if (gitChecksum(it) != checksum) throw IOException("$path isn't up to date on GitHub's side yet")
			}
			File(staging, path).apply { parentFile?.mkdirs() }.writeBytes(data)
		}

		// Checked before it takes the place of anything
		BettsCatalog.read(FolderFiles(staging, version))
		val target = File(root, version)
		target.deleteRecursively()
		if (!staging.renameTo(target)) throw IOException("Unable to save the new look")
		return FolderFiles(target, version)
	}

	fun get(address: String, limit: Long): ByteArray {
		val connection = URL(address).openConnection() as HttpURLConnection
		connection.connectTimeout = TIMEOUT_MS
		connection.readTimeout = TIMEOUT_MS
		connection.setRequestProperty("User-Agent", "betts-tv-app")
		try {
			if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("$address answered ${connection.responseCode}")
			return connection.inputStream.use { stream ->
				val data = java.io.ByteArrayOutputStream()
				val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
				while (true) {
					val read = stream.read(buffer)
					if (read < 0) break
					data.write(buffer, 0, read)
					if (data.size() > limit) throw IOException("$address is too large")
				}
				data.toByteArray()
			}
		} finally {
			connection.disconnect()
		}
	}

	fun gitChecksum(data: ByteArray): String = MessageDigest.getInstance("SHA-1")
		.apply { update("blob ${data.size}\u0000".toByteArray()) }
		.digest(data)
		.joinToString("") { "%02x".format(it) }
}
