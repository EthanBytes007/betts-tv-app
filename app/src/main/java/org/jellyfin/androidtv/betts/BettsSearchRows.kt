package org.jellyfin.androidtv.betts

import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.constant.ImageType
import org.jellyfin.androidtv.ui.base.JellyfinTheme
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.composable.AsyncImage
import org.jellyfin.androidtv.ui.composable.item.ItemCard
import org.jellyfin.androidtv.ui.composable.item.ItemCardBaseItemOverlay
import org.jellyfin.androidtv.ui.itemhandling.BaseItemDtoBaseRowItem
import org.jellyfin.androidtv.util.apiclient.getUrl
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.koin.compose.koinInject
import timber.log.Timber

/** One line of titles. */
data class BettsRow(val name: String, val items: List<BaseItemDto>) {
	/** Says which card this is, also after leaving the page. The same title can be in two rows. */
	fun key(item: BaseItemDto) = "$name/${item.id}"
}

/** Where to go in [rows]: back to the card with this key if it's still there, or else the first one. */
fun cardToSelect(rows: List<BettsRow>, key: String?): Pair<Int, String>? {
	rows.forEachIndexed { index, row -> row.items.firstOrNull { row.key(it) == key }?.let { return index to row.key(it) } }
	return rows.indexOfFirst { it.items.isNotEmpty() }.takeIf { it >= 0 }?.let { it to rows[it].key(rows[it].items.first()) }
}

@Suppress("MagicNumber")
@Composable
fun BettsRowName(name: String) = Text(
	text = name,
	color = Color.White,
	fontSize = 18.sp,
	fontWeight = FontWeight.W600,
	modifier = Modifier.padding(start = 48.dp, bottom = 8.dp),
)

/** [select] is the key of the card that should get the selection, and [onSelected] is called once it has. */
@Composable
fun BettsCards(
	row: BettsRow,
	select: String?,
	onSelected: () -> Unit,
	onFocus: (BaseItemDto) -> Unit,
	onOpen: (BaseItemDto, String) -> Unit,
) {
	val start = remember { row.items.indexOfFirst { row.key(it) == select }.coerceAtLeast(0) }

	val state = rememberLazyListState((start - 1).coerceAtLeast(0))
	val first by remember { derivedStateOf { state.firstVisibleItemIndex } }
	val entry = remember { FocusRequester() }

	Column {
		BettsRowName(row.name)
		LazyRow(
			state = state,
			contentPadding = PaddingValues(horizontal = 48.dp),
			horizontalArrangement = Arrangement.spacedBy(14.dp),
			modifier = Modifier.focusRestorer(entry).focusGroup(),
		) {
			itemsIndexed(row.items, key = { index, item -> "$index/${item.id}" }) { index, item ->
				val key = row.key(item)
				BettsCard(item, if (index == first) Modifier.focusRequester(entry) else Modifier, selectNow = key == select, onSelected = onSelected, onFocus = { onFocus(item) }, onOpen = { onOpen(item, key) })
			}
		}
	}
}

private const val SELECT_TRIES = 30
private const val SELECT_HELD = 6
private const val SELECT_STEP_MS = 50L

private val WIDE = setOf(BaseItemKind.EPISODE, BaseItemKind.VIDEO, BaseItemKind.LIVE_TV_PROGRAM, BaseItemKind.PROGRAM, BaseItemKind.TV_PROGRAM, BaseItemKind.PHOTO)
private val SQUARE = setOf(
	BaseItemKind.PERSON, BaseItemKind.MUSIC_ARTIST, BaseItemKind.MUSIC_ALBUM, BaseItemKind.AUDIO, BaseItemKind.PLAYLIST,
	BaseItemKind.PHOTO_ALBUM, BaseItemKind.LIVE_TV_CHANNEL, BaseItemKind.TV_CHANNEL,
)
private val ROUND = setOf(BaseItemKind.PERSON, BaseItemKind.MUSIC_ARTIST)

@Suppress("MagicNumber")
@Composable
private fun BettsCard(item: BaseItemDto, modifier: Modifier, selectNow: Boolean, onSelected: () -> Unit, onFocus: () -> Unit, onOpen: () -> Unit) {
	val api = koinInject<ApiClient>()
	val context = LocalContext.current
	val density = LocalDensity.current
	val view = LocalView.current
	val requester = remember { FocusRequester() }
	val interactions = remember { MutableInteractionSource() }
	val focused by interactions.collectIsFocusedAsState()
	var isSelected by remember { mutableStateOf(false) }

	val card = remember(item) { BaseItemDtoBaseRowItem(item) }
	val image = remember(item) { card.getImage(ImageType.POSTER) }
	val size = when (item.type) {
		in WIDE -> DpSize(208.dp, 117.dp)
		in SQUARE -> DpSize(120.dp, 120.dp)
		else -> DpSize(112.dp, 168.dp)
	}
	val shape = if (item.type in ROUND) CircleShape else JellyfinTheme.shapes.medium

	if (selectNow) {
		LaunchedEffect(Unit) {
			// Coming back from another page, that page can take the selection along while it fades out
			Timber.i("Search goes to ${item.name}, page has focus ${view.hasFocus()}, window ${view.hasWindowFocus()}, attached ${view.isAttachedToWindow}")
			var held = 0
			repeat(SELECT_TRIES) {
				if (isSelected) held++ else {
					held = 0
					Timber.i("Search asks for the card: ${requester.requestFocus()}, page has focus ${view.hasFocus()}")
				}
				if (held >= SELECT_HELD) {
					onSelected()
					return@LaunchedEffect
				}
				delay(SELECT_STEP_MS)
			}
			onSelected()
		}
	}

	Column(
		horizontalAlignment = Alignment.CenterHorizontally,
		modifier = modifier
			.width(size.width)
			.focusRequester(requester)
			.onFocusChanged {
				if (it.isFocused && !isSelected) onFocus()
				if (it.isFocused != isSelected) Timber.i("Search card ${item.name} selected ${it.isFocused}")
				isSelected = it.isFocused
			}
			.clickable(interactionSource = interactions, indication = null, onClick = onOpen),
	) {
		ItemCard(
			image = {
				if (image != null) {
					AsyncImage(
						url = remember(image) { with(density) { image.getUrl(api, fillWidth = size.width.roundToPx(), fillHeight = size.height.roundToPx()) } },
						blurHash = image.blurHash,
						aspectRatio = size.width / size.height,
						scaleType = if (item.type == BaseItemKind.LIVE_TV_CHANNEL || item.type == BaseItemKind.TV_CHANNEL) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP,
						modifier = Modifier.fillMaxSize(),
					)
				} else {
					Image(
						painter = painterResource(if (item.type in ROUND) R.drawable.ic_user else R.drawable.ic_clapperboard),
						contentDescription = null,
						modifier = Modifier.fillMaxSize(0.4f).align(Alignment.Center),
					)
				}
			},
			// The marks for watched and favorite would be cut off by a circle
			overlay = if (item.type in ROUND) null else ({ ItemCardBaseItemOverlay(item) }),
			shape = shape,
			modifier = Modifier
				.size(size)
				.then(if (focused) Modifier.border(3.dp, Color.White, shape) else Modifier),
		)

		Spacer(Modifier.height(6.dp))
		Words(card.getCardName(context).orEmpty(), if (focused) Color.White else Color(0xE6FFFFFF), 13)
		val below = card.getSubText(context)?.takeIf { it.isNotBlank() } ?: item.productionYear?.takeIf { item.type == BaseItemKind.MOVIE || item.type == BaseItemKind.SERIES }?.toString()
		if (below != null) Words(below, Color(0xB3FFFFFF), 11)
	}
}

@Composable
private fun Words(text: String, color: Color, size: Int) =
	Text(text, color = color, fontSize = size.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
