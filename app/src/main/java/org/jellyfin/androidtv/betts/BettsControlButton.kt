package org.jellyfin.androidtv.betts

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.ViewGroup
import android.widget.ImageView
import androidx.compose.ui.graphics.toArgb
import androidx.leanback.R

/** The round spot behind a button in the video player. It fills with the look's color when selected. */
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

		val icon = (parent as? ViewGroup)?.findViewById<ImageView>(R.id.icon) ?: return
		if (gainFocus) icon.setColorFilter(BettsLooks.colors.onAccent.toArgb(), PorterDuff.Mode.SRC_IN) else icon.clearColorFilter()
	}
}
