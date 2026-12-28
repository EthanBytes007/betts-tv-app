package org.jellyfin.androidtv.betts

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.isVisible
import kotlinx.coroutines.delay
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.databinding.ViewRowDetailsBinding
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.preference.constant.ClockBehavior
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.browsing.composable.inforow.InfoRowCommunityRating
import org.jellyfin.androidtv.ui.browsing.composable.inforow.InfoRowCriticRating
import org.jellyfin.androidtv.ui.composable.resolutionNameOrNull
import org.jellyfin.androidtv.ui.itemdetail.MyDetailsOverviewRow
import org.jellyfin.androidtv.util.dp
import org.jellyfin.androidtv.util.getTimeFormatter
import org.jellyfin.androidtv.util.sdk.compat.canResume
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PersonKind
import org.jellyfin.sdk.model.api.VideoRangeType
import org.koin.compose.koinInject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val TICKS_PER_MINUTE = 600_000_000L
private const val NANOS_PER_TICK = 100L
private const val CLOCK_MS = 15_000L

/** The line under the title, in the order of the website: year, length, rating, stars and when it ends. */
@Suppress("MagicNumber")
@Composable
fun BettsTitleInfo(item: BaseItemDto) {
	val context = LocalContext.current
	val clock = koinInject<UserPreferences>()[UserPreferences.clockBehavior]
	val ticks = item.runTimeTicks?.takeIf { it > 0 && item.type != BaseItemKind.PERSON && item.type != BaseItemKind.MUSIC_ARTIST }
	val now by produceState(LocalDateTime.now()) {
		while (true) {
			delay(CLOCK_MS)
			value = LocalDateTime.now()
		}
	}

	Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
		listOfNotNull(date(item), item.status.takeIf { item.type == BaseItemKind.SERIES }, ticks?.let { length(it, context) }).forEach { Words(it) }

		item.officialRating?.takeIf { it.isNotBlank() }?.let { rating ->
			Text(
				text = rating,
				color = androidx.compose.ui.graphics.Color.White,
				fontSize = 12.sp,
				fontWeight = FontWeight.W600,
				modifier = Modifier
					.border(1.dp, androidx.compose.ui.graphics.Color(0x99FFFFFF), RoundedCornerShape(4.dp))
					.padding(horizontal = 6.dp, vertical = 1.dp),
			)
		}
		item.communityRating?.let { InfoRowCommunityRating(it / 10f) }
		item.criticRating?.let { InfoRowCriticRating(it / 100f) }

		if (ticks != null && item.type != BaseItemKind.SERIES && (clock == ClockBehavior.ALWAYS || clock == ClockBehavior.IN_MENUS)) {
			val left = if (item.canResume) ticks - (item.userData?.playbackPositionTicks ?: 0L) else ticks
			val end = item.endDate?.takeIf { item.type == BaseItemKind.PROGRAM } ?: now.plusNanos(left * NANOS_PER_TICK)
			Words("${stringResource(R.string.lbl_ends)} ${context.getTimeFormatter().format(end)}")
		}
	}
}

@Suppress("MagicNumber")
@Composable
private fun Words(text: String) = Text(text, color = androidx.compose.ui.graphics.Color(0xE6FFFFFF), fontSize = 15.sp, fontWeight = FontWeight.W500, maxLines = 1)

private fun date(item: BaseItemDto): String? = when (item.type) {
	BaseItemKind.EPISODE, BaseItemKind.PERSON -> item.premiereDate?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
	else -> null
} ?: item.productionYear?.toString()

@Suppress("MagicNumber")
private fun length(ticks: Long, context: Context): String {
	val minutes = ((ticks + TICKS_PER_MINUTE - 1) / TICKS_PER_MINUTE).toInt()
	return if (minutes >= 60) context.getString(R.string.runtime_hours_minutes, minutes / 60, minutes % 60) else context.getString(R.string.runtime_minutes, minutes)
}

/** Fills in what is below the buttons: the version, picture, sound and subtitles, and who made it. */
fun ViewRowDetailsBinding.showTitleDetails(row: MyDetailsOverviewRow) {
	showTracks(row)

	val item = row.item
	fdTagline.text = item.taglines?.firstOrNull()?.trim()
	fdTagline.isVisible = !fdTagline.text.isNullOrBlank()

	fdFacts.removeAllViews()
	if (item.type == BaseItemKind.PERSON || item.type == BaseItemKind.MUSIC_ARTIST) return
	fun people(kind: PersonKind) = item.people.orEmpty().filter { it.type == kind }.mapNotNull { it.name }.distinct()
	listOf(
		R.string.lbl_seasons to listOfNotNull(item.childCount?.takeIf { item.type == BaseItemKind.SERIES }?.toString()),
		R.string.lbl_genres to item.genres.orEmpty(),
		R.string.betts_director to people(PersonKind.DIRECTOR),
		R.string.betts_writer to people(PersonKind.WRITER),
		R.string.betts_studio to item.studios.orEmpty().mapNotNull { it.name },
	).filter { it.second.isNotEmpty() }.forEach { (label, names) -> fdFacts.addView(fact(root.context, root.context.getString(label), names.joinToString(", "))) }
}

/** The lines that say what will play. Audio and subtitles can be changed when there is a choice. */
fun ViewRowDetailsBinding.showTracks(row: MyDetailsOverviewRow) {
	val context = root.context
	fdTracks.removeAllViews()
	val source = row.source ?: return
	val streams = source.mediaStreams.orEmpty()

	val versions = row.item.mediaSources.orEmpty()
	if (versions.size > 1) {
		fdTracks.addView(BettsTrackRow(context, context.getString(R.string.betts_version), source.name.orEmpty()) { anchor ->
			anchor.choose(versions.mapIndexed { index, version -> index to version.name.orEmpty() }, row.selectedMediaSourceIndex) { row.onVersion?.accept(it) }
		})
	}

	streams.firstOrNull { it.type == MediaStreamType.VIDEO }?.let { fdTracks.addView(BettsTrackRow(context, context.getString(R.string.betts_video), picture(it))) }

	val sounds = streams.filter { it.type == MediaStreamType.AUDIO }
	if (sounds.isNotEmpty()) {
		val label = context.getString(R.string.betts_audio)
		val shown = name(sounds.firstOrNull { it.index == row.audioIndex } ?: sounds.first())
		fdTracks.addView(BettsTrackRow(context, label, shown, if (sounds.size < 2) null else { anchor ->
			anchor.choose(sounds.map { it.index to name(it) }, row.audioIndex) { index ->
				row.audioIndex = index
				anchor.value = name(sounds.first { it.index == index })
			}
		}))
	}

	val subtitles = streams.filter { it.type == MediaStreamType.SUBTITLE }
	if (subtitles.isNotEmpty()) {
		val off = context.getString(R.string.betts_off)
		val shown = subtitles.firstOrNull { it.index == row.subtitleIndex }?.let(::name) ?: off
		fdTracks.addView(BettsTrackRow(context, context.getString(R.string.pref_customization_subtitles), shown) { anchor ->
			anchor.choose(listOf(-1 to off) + subtitles.map { it.index to name(it) }, row.subtitleIndex ?: -1) { index ->
				row.subtitleIndex = index
				anchor.value = subtitles.firstOrNull { it.index == index }?.let(::name) ?: off
			}
		})
	}
}

private fun name(stream: MediaStream) = stream.displayTitle ?: stream.title ?: stream.language ?: "${stream.index}"

/** Short, because the names that come with files can be longer than the screen. */
private fun picture(stream: MediaStream): String {
	val size = stream.width?.let { width -> stream.height?.let { height -> (resolutionNameOrNull(width, height, stream.isInterlaced) ?: "SD") } }
	val range = when (stream.videoRangeType) {
		VideoRangeType.HDR10 -> "HDR10"
		VideoRangeType.HDR10_PLUS -> "HDR10+"
		VideoRangeType.HLG -> "HLG"
		VideoRangeType.SDR, VideoRangeType.UNKNOWN -> "SDR".takeIf { stream.videoRangeType == VideoRangeType.SDR }
		else -> "Dolby Vision"
	}
	return listOfNotNull(size, stream.codec?.uppercase(), range).joinToString("  ")
}

private fun BettsTrackRow.choose(choices: List<Pair<Int, String>>, current: Int?, onPick: (Int) -> Unit) = BettsMenu(context, box, Gravity.START).apply {
	choices.forEachIndexed { order, (id, name) -> menu.add(0, id, order, name).isChecked = id == current }
	menu.setGroupCheckable(0, true, true)
	choices.indexOfFirst { it.first == current }.takeIf { it >= 0 }?.let { menu.getItem(it).isChecked = true }
	setOnMenuItemClickListener { item ->
		onPick(item.itemId)
		true
	}
}.show()

@Suppress("MagicNumber")
private fun fact(context: Context, label: String, names: String) = LinearLayout(context).apply {
	addView(TextView(context).apply {
		text = label
		textSize = 13f
		setTextColor(0xB3FFFFFF.toInt())
	}, LinearLayout.LayoutParams(84.dp(context), ViewGroup.LayoutParams.WRAP_CONTENT))
	addView(TextView(context).apply {
		text = names
		textSize = 13f
		isSingleLine = true
		ellipsize = TextUtils.TruncateAt.END
		setTypeface(typeface, android.graphics.Typeface.BOLD)
		setTextColor(Color.WHITE)
	}, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
}

/** A label with its value. With [onChoose] it can be selected, and says so with an arrow. */
@Suppress("MagicNumber")
class BettsTrackRow(context: Context, label: String, value: String, private val onChoose: ((BettsTrackRow) -> Unit)? = null) : LinearLayout(context) {
	private val words = TextView(context)
	private val arrow = TextView(context)
	val box = LinearLayout(context)

	var value: String = value
		set(new) {
			field = new
			words.text = new
			contentDescription = "$name, $new"
		}
	private val name = label

	init {
		gravity = Gravity.CENTER_VERTICAL
		setPadding(0, 2.dp(context), 0, 2.dp(context))
		addView(TextView(context).apply {
			text = label
			textSize = 14f
			setTextColor(0xE6FFFFFF.toInt())
		}, LayoutParams(84.dp(context), ViewGroup.LayoutParams.WRAP_CONTENT))

		words.apply {
			textSize = 14f
			isSingleLine = true
			ellipsize = TextUtils.TruncateAt.END
		}
		arrow.apply {
			text = "\u25BE"
			textSize = 14f
			isVisible = onChoose != null
		}
		box.apply {
			gravity = Gravity.CENTER_VERTICAL
			if (onChoose != null) setPadding(10.dp(context), 3.dp(context), 10.dp(context), 3.dp(context)) else setPadding(10.dp(context), 1.dp(context), 0, 1.dp(context))
			addView(words, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
			addView(arrow)
		}
		addView(box, LayoutParams(400.dp(context), ViewGroup.LayoutParams.WRAP_CONTENT))
		this.value = value

		if (onChoose != null) {
			isFocusable = true
			isFocusableInTouchMode = true
			isClickable = true
			if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) defaultFocusHighlightEnabled = false
			setOnClickListener { onChoose.invoke(this) }
		}
		paint(false)
	}

	override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
		super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
		paint(gainFocus)
	}

	private fun paint(selected: Boolean) {
		val look = BettsLooks.colors
		val ink = if (selected) look.onAccent.toArgb() else Color.WHITE
		words.setTextColor(if (onChoose == null) 0xB3FFFFFF.toInt() else ink)
		arrow.setTextColor(ink)
		box.background = if (onChoose == null) null else GradientDrawable().apply {
			cornerRadius = 7.dp(context).toFloat()
			setColor(if (selected) look.accent.toArgb() else 0x29FFFFFF)
		}
	}
}

/** What the server would play by itself, which includes what someone picked for this title before. */
fun MediaSourceInfo.usualAudio() = defaultAudioStreamIndex?.takeIf { index -> mediaStreams.orEmpty().any { it.index == index && it.type == MediaStreamType.AUDIO } }
	?: mediaStreams.orEmpty().firstOrNull { it.type == MediaStreamType.AUDIO }?.index

fun MediaSourceInfo.usualSubtitle() = defaultSubtitleStreamIndex?.takeIf { index -> mediaStreams.orEmpty().any { it.index == index && it.type == MediaStreamType.SUBTITLE } } ?: -1
