package org.jellyfin.androidtv.betts

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.LinearLayout
import android.widget.ListPopupWindow
import android.widget.PopupMenu
import android.widget.TextView
import androidx.appcompat.view.menu.MenuBuilder
import androidx.appcompat.view.menu.MenuItemImpl
import androidx.compose.ui.graphics.toArgb

/**
 * A pop-up menu in the colors of the look. It is used like Android's own [PopupMenu], which can only
 * have colors that are fixed when the app is built.
 */
@SuppressLint("RestrictedApi")
@Suppress("MagicNumber")
class BettsMenu @JvmOverloads constructor(
	private val context: Context,
	private val anchor: View?,
	private val gravity: Int = Gravity.NO_GRAVITY,
) {
	private val builder = MenuBuilder(context)
	private var clickListener: PopupMenu.OnMenuItemClickListener? = null
	private var dismissListener: Runnable? = null
	private var window: ListPopupWindow? = null

	val menu: Menu get() = builder

	init {
		builder.setCallback(object : MenuBuilder.Callback {
			override fun onMenuItemSelected(menu: MenuBuilder, item: MenuItem) = clickListener?.onMenuItemClick(item) ?: false
			override fun onMenuModeChange(menu: MenuBuilder) = Unit
		})
	}

	fun setOnMenuItemClickListener(listener: PopupMenu.OnMenuItemClickListener?) {
		clickListener = listener
	}

	fun setOnDismissListener(listener: Runnable?) {
		dismissListener = listener
	}

	fun show() = show(builder)

	fun dismiss() {
		window?.dismiss()
	}

	private fun show(shown: MenuBuilder) {
		val items = shown.visibleItems.toList()
		if (items.isEmpty() || anchor?.isAttachedToWindow != true) return
		val rows = Rows(items)
		var next: MenuBuilder? = null
		var chosen: MenuItemImpl? = null

		window = ListPopupWindow(context).apply {
			anchorView = anchor
			isModal = true
			setAdapter(rows)
			setContentWidth(rows.width())
			setDropDownGravity(gravity)
			setBackgroundDrawable(rounded(BettsLooks.colors.surface.copy(alpha = 0.96f).toArgb(), 16))
			setListSelector(InsetDrawable(rounded(BettsLooks.colors.accent.toArgb(), 11), dp(5)))
			setOnItemClickListener { _, _, position, _ ->
				chosen = items[position]
				next = items[position].subMenu as? MenuBuilder
				dismiss()
			}
			setOnDismissListener {
				window = null
				val submenu = next
				if (submenu != null) {
					show(submenu)
				} else {
					dismissListener?.run()
					chosen?.invoke()
				}
			}
			show()
			listView?.apply {
				divider = null
				isVerticalScrollBarEnabled = false
			}
			setSelection(items.indexOfFirst { it.isChecked }.coerceAtLeast(0))
		}
	}

	private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()

	private fun rounded(color: Int, radius: Int): Drawable = GradientDrawable().apply {
		setColor(color)
		cornerRadius = dp(radius).toFloat()
	}

	private inner class Rows(private val items: List<MenuItemImpl>) : BaseAdapter() {
		private val withChecks = items.any { it.isCheckable }
		private val colors = ColorStateList(
			arrayOf(
				intArrayOf(-android.R.attr.state_enabled),
				intArrayOf(android.R.attr.state_selected),
				intArrayOf(android.R.attr.state_pressed),
				intArrayOf(),
			),
			intArrayOf(0x66FFFFFF, BettsLooks.colors.onAccent.toArgb(), BettsLooks.colors.onAccent.toArgb(), 0xFFFFFFFF.toInt()),
		)

		override fun getCount() = items.size
		override fun getItem(position: Int) = items[position]
		override fun getItemId(position: Int) = position.toLong()
		override fun areAllItemsEnabled() = items.all { it.isEnabled }
		override fun isEnabled(position: Int) = items[position].isEnabled

		override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
			val row = convertView as? LinearLayout ?: newRow()
			val item = items[position]
			(row.getChildAt(0) as TextView).text = if (item.isChecked) "\u2713" else ""
			(row.getChildAt(1) as TextView).text = item.title
			row.contentDescription = item.title
			row.isEnabled = item.isEnabled
			return row
		}

		private fun newRow() = LinearLayout(context).apply {
			gravity = Gravity.CENTER_VERTICAL
			minimumHeight = dp(46)
			setPaddingRelative(dp(20), dp(5), dp(24), dp(5))
			addView(words().apply { visibility = if (withChecks) View.VISIBLE else View.GONE }, LinearLayout.LayoutParams(dp(28), ViewGroup.LayoutParams.WRAP_CONTENT))
			addView(words(), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
		}

		private fun words() = TextView(context).apply {
			textSize = 15f
			isSingleLine = true
			setTextColor(colors)
			isDuplicateParentStateEnabled = true
		}

		fun width(): Int {
			val any = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
			val widest = items.indices.maxOf { getView(it, null, null).apply { measure(any, any) }.measuredWidth }
			// A little more, or the last letters are cut off by the rounded selection
			return (widest + dp(16)).coerceIn(dp(200), dp(520))
		}
	}
}
