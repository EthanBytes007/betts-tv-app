package org.jellyfin.androidtv.ui.presentation

import androidx.core.view.updatePadding
import org.jellyfin.androidtv.util.dp
import androidx.core.view.updateLayoutParams
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.leanback.widget.RowPresenter
import org.jellyfin.androidtv.ui.DetailRowView
import org.jellyfin.androidtv.ui.itemdetail.MyDetailsOverviewRow
import org.jellyfin.androidtv.util.InfoLayoutHelper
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

			InfoLayoutHelper.addInfoRow(view.context, row.item, row.item.mediaSources?.getOrNull(row.selectedMediaSourceIndex), binding.fdMainInfoRow, false)
			binding.fdGenreRow.text = row.item.genres?.joinToString(", ")
			binding.fdGenreRow.isVisible = !row.item.genres.isNullOrEmpty()

			binding.infoTitle1.text = row.infoItem1?.label
			binding.infoValue1.text = row.infoItem1?.value
			binding.infoRow1.isVisible = !row.infoItem1?.value.isNullOrBlank()

			binding.infoTitle2.text = row.infoItem2?.label
			binding.infoValue2.text = row.infoItem2?.value
			binding.infoRow2.isVisible = !row.infoItem2?.value.isNullOrBlank()

			binding.infoTitle3.text = row.infoItem3?.label
			binding.infoValue3.text = row.infoItem3?.value
			binding.infoRow3.isVisible = !row.infoItem3?.value.isNullOrBlank()

			// Posters are tall and episode thumbnails are wide
			val aspect = row.item.primaryImageAspectRatio ?: if (row.item.type == BaseItemKind.EPISODE) 16.0 / 9.0 else 2.0 / 3.0
			val context = view.context
			binding.mainImage.isVisible = row.imageDrawable != null
			binding.mainImage.updateLayoutParams {
				width = if (aspect > 1.0) 300.dp(context) else (320 * aspect).toInt().dp(context)
				height = if (aspect > 1.0) (300 / aspect).toInt().dp(context) else 320.dp(context)
			}
			binding.mainImage.load(row.imageDrawable, null, null, aspect, 0)

			setSummary(row.summary)

			if (row.item.type == BaseItemKind.PERSON) {
				binding.fdSummaryText.maxLines = 9
				binding.fdGenreRow.isVisible = false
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

		fun setInfoValue3(text: String?) {
			binding.infoValue3.text = text
		}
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
