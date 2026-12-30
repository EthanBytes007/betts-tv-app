package org.jellyfin.androidtv.betts

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.isInvisible
import androidx.leanback.R
import org.jellyfin.androidtv.R as AppR

/** The round spot behind a button in the video player. When selected it fills with the look's color and shows its name. */
@SuppressLint("AppCompatCustomView") // Leanback expects a plain ImageView
class BettsControlButton @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
	defStyle: Int = 0,
) : ImageView(context, attrs, defStyle) {
	override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
		super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
		background = if (!gainFocus) null else GradientDrawable().apply {
			shape = GradientDrawable.OVAL
			setColor(BettsLooks.colors.accent.toArgb())
		}

		showName(gainFocus)

		val icon = (parent as? ViewGroup)?.findViewById<ImageView>(R.id.icon) ?: return
		if (gainFocus) icon.setColorFilter(BettsLooks.colors.onAccent.toArgb(), PorterDuff.Mode.SRC_IN) else icon.clearColorFilter()
	}

	/** Changes while selected, such as from Pause to Play. */
	override fun setContentDescription(description: CharSequence?) {
		super.setContentDescription(description)
		if (isFocused) showName(true)
	}

	private fun showName(visible: Boolean) {
		val name = rootView?.findViewById<TextView>(AppR.id.button_name) ?: return
		val words = contentDescription
		name.isInvisible = !visible || words.isNullOrEmpty()
		if (name.isInvisible) return

		name.text = words
		name.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
		val row = name.parent as ViewGroup
		val here = IntArray(2).also(::getLocationInWindow)[0] - IntArray(2).also(row::getLocationInWindow)[0]
		val most = (row.width - row.paddingEnd - name.measuredWidth).toFloat().coerceAtLeast(0f)
		val left = (here + (width - name.measuredWidth) / 2f).coerceIn(0f, most)
		name.translationX = left - row.paddingStart
	}
}
