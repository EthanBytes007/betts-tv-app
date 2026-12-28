package org.jellyfin.androidtv.ui.search

import android.content.Context
import androidx.leanback.widget.Row
import org.jellyfin.androidtv.constant.QueryType
import org.jellyfin.androidtv.ui.itemhandling.BaseItemDtoBaseRowItem
import org.jellyfin.androidtv.ui.itemhandling.ItemLauncher
import org.jellyfin.androidtv.ui.itemhandling.ItemRowAdapter
import org.jellyfin.androidtv.ui.presentation.CardPresenter
import org.jellyfin.androidtv.ui.presentation.MutableObjectAdapter
import org.jellyfin.sdk.model.api.BaseItemDto

/** Opens results the way the rest of the app does. */
class SearchFragmentDelegate(
	private val context: Context,
	private val itemLauncher: ItemLauncher,
) {
	fun open(item: BaseItemDto) {
		// The launcher asks the list where an item comes from, for example to play one song instead of all
		val list = ItemRowAdapter(context, listOf(item), CardPresenter(), MutableObjectAdapter<Row>(CardPresenter()), QueryType.Search)
		itemLauncher.launch(BaseItemDtoBaseRowItem(item), list, context)
	}
}
