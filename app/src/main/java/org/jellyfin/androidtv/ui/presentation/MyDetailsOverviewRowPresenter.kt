package org.jellyfin.androidtv.ui.presentation

import androidx.core.view.updatePadding
import org.jellyfin.androidtv.util.dp
import androidx.core.view.updateLayoutParams
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.leanback.widget.RowPresenter
import androidx.compose.ui.platform.ComposeView
import org.jellyfin.androidtv.betts.BettsTitleInfo
import org.jellyfin.androidtv.betts.showTitleDetails
import org.jellyfin.androidtv.betts.showTracks
import org.jellyfin.androidtv.ui.DetailRowView
import org.jellyfin.androidtv.ui.itemdetail.MyDetailsOverviewRow
import org.jellyfin.androidtv.util.MarkdownRenderer
import org.jellyfin.sdk.model.api.BaseItemKind

class MyDetailsOverviewRowPresenter(
	private val markdownRenderer: MarkdownRenderer,
) : RowPresenter() {
	class ViewHolder(
		private val detailRowView: DetailRowView,
		private val markdownRenderer: MarkdownRenderer,
	) : RowPresenter.ViewHolder(detailRowView) {
		private val binding get() = detailRowView.binding

		fun setItem(row: MyDetailsOverviewRow) {
			val isEpisode = row.item.type == BaseItemKind.EPISODE && row.item.seriesName != null
			setTitle(if (isEpisode) row.item.seriesName else row.item.name)
			binding.fdSubtitle.isVisible = isEpisode
			if (isEpisode) {
				val number = listOfNotNull(row.item.parentIndexNumber?.let { "S$it" }, row.item.indexNumber?.let { "E$it" }).joinToString(" ")
				binding.fdSubtitle.text = listOf(number, row.item.name.orEmpty()).filter { it.isNotBlank() }.joinToString(": ")
			}

			val item = row.item
			(binding.fdMainInfoRow.getChildAt(0) as? ComposeView ?: ComposeView(view.context).also { binding.fdMainInfoRow.addView(it) })
				.setContent { BettsTitleInfo(item) }
			binding.fdGenreRow.isVisible = false
			binding.showTitleDetails(row)

			// Posters are tall and episode thumbnails are wide
			val aspect = row.item.primaryImageAspectRatio ?: if (row.item.type == BaseItemKind.EPISODE) 16.0 / 9.0 else 2.0 / 3.0
			val context = view.context
			binding.mainImage.isVisible = row.imageDrawable != null
			binding.mainImage.updateLayoutParams {
				width = if (aspect > 1.0) 300.dp(context) else (POSTER_HEIGHT * aspect).toInt().dp(context)
				height = if (aspect > 1.0) (300 / aspect).toInt().dp(context) else POSTER_HEIGHT.dp(context)
			}
			binding.mainImage.load(row.imageDrawable, null, null, aspect, 0)

			setSummary(row.summary)

			if (row.item.type == BaseItemKind.PERSON) {
				binding.fdSummaryText.maxLines = 9
			}

			binding.fdButtonRow.removeAllViews()
			for (button in row.actions) {
				val parent = button.parent
				if (parent is ViewGroup) parent.removeView(button)

				button.updatePadding(right = (if (button.wide) 10 else 2).dp(context))
				binding.fdButtonRow.addView(button)
			}
		}

		fun setTitle(title: String?) {
			binding.fdTitle.text = title
		}

		fun setSummary(summary: String?) {
			binding.fdSummaryText.text = summary?.let { markdownRenderer.toMarkdownSpanned(it) }
		}

		/** The page came back into view after something was watched. */
		fun updateTracks(row: MyDetailsOverviewRow) {
			// Not while someone is on one of them
			if (!binding.fdTracks.hasFocus()) binding.showTracks(row)
		}

		fun focusTracks() {
			binding.fdTracks.requestFocus()
		}
	}

	private companion object {
		const val POSTER_HEIGHT = 360
	}

	var viewHolder: ViewHolder? = null
		private set

	init {
		syncActivatePolicy = SYNC_ACTIVATED_CUSTOM
	}

	override fun createRowViewHolder(parent: ViewGroup): ViewHolder {
		val view = DetailRowView(parent.context)
		viewHolder = ViewHolder(view, markdownRenderer)
		return viewHolder!!
	}

	override fun onBindRowViewHolder(viewHolder: RowPresenter.ViewHolder, item: Any) {
		super.onBindRowViewHolder(viewHolder, item)
		if (item !is MyDetailsOverviewRow) return
		if (viewHolder !is ViewHolder) return

		viewHolder.setItem(item)
	}

	override fun onSelectLevelChanged(holder: RowPresenter.ViewHolder) = Unit
}
