package org.jellyfin.androidtv.ui

import org.jellyfin.androidtv.betts.BettsLooks
import androidx.core.view.updatePadding
import androidx.core.view.updateLayoutParams
import androidx.core.view.isGone
import androidx.compose.ui.graphics.toArgb
import android.view.ViewGroup
import android.view.View
import android.graphics.drawable.GradientDrawable
import android.graphics.Color
import android.content.res.ColorStateList
import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.annotation.DrawableRes
import androidx.core.view.isVisible
import androidx.core.view.setPadding
import org.jellyfin.androidtv.databinding.TextUnderButtonBinding
import org.jellyfin.androidtv.util.AndroidVersion
import org.jellyfin.androidtv.util.dp

class TextUnderButton @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
	defStyleAttr: Int = 0,
	defStyleRes: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr, defStyleRes) {
	val binding = TextUnderButtonBinding.inflate(LayoutInflater.from(context), this, true)

	// Android also asks for a repaint while the parent class is still being set up
	private var ready = false

	/** The main action is a wide button with its name on it. The rest are round. */
	var wide = false
		set(value) {
			field = value
			binding.wideLabel.isVisible = value
			binding.pill.updateLayoutParams { width = if (value) ViewGroup.LayoutParams.WRAP_CONTENT else Style.SIZE.dp(context) }
			binding.pill.minimumWidth = if (value) Style.WIDE.dp(context) else 0
			binding.pill.updatePadding(left = if (value) Style.WIDE_PADDING.dp(context) else 0, right = if (value) Style.WIDE_PADDING.dp(context) else 0)
			binding.label.isGone = value
			paint()
		}

	init {
		isFocusable = true
		isFocusableInTouchMode = true
		descendantFocusability = FOCUS_BLOCK_DESCENDANTS
		if (AndroidVersion.isAtLeastO) defaultFocusHighlightEnabled = false
		clipChildren = false
		ready = true
		paint()
	}

	override fun drawableStateChanged() {
		super.drawableStateChanged()
		if (ready) paint()
	}

	private fun paint() {
		val look = BettsLooks.colors
		val selected = isFocused
		val filled = wide || selected

		binding.pill.background = GradientDrawable().apply {
			cornerRadius = (if (wide) Style.WIDE_ROUNDING else Style.SIZE / 2).dp(context).toFloat()
			setColor(if (filled) look.accent.toArgb() else Style.BUTTON)
		}
		binding.pill.foreground = if (!wide || !selected) null else GradientDrawable().apply {
			cornerRadius = Style.WIDE_ROUNDING.dp(context).toFloat()
			setStroke(Style.RING.dp(context), look.lamp.toArgb())
		}
		binding.pill.scaleX = if (selected && !wide) Style.FOCUS_SCALE else 1f
		binding.pill.scaleY = if (selected && !wide) Style.FOCUS_SCALE else 1f

		// Watched and favorite light up in brass
		val ink = if (filled) look.onAccent.toArgb() else if (isActivated) look.lamp.toArgb() else Color.WHITE
		binding.imageButton.imageTintList = ColorStateList.valueOf(if (isActivated && selected) Style.ACTIVE_ON_LIGHT else ink)
		binding.wideLabel.setTextColor(ink)
		binding.label.visibility = if (wide) View.GONE else if (selected) View.VISIBLE else View.INVISIBLE
	}

	fun setLabel(text: String?) {
		binding.label.text = text
		binding.wideLabel.text = text
		binding.imageButton.contentDescription = text
	}

	fun setIcon(@DrawableRes resource: Int, maxHeight: Int? = null) {
		binding.imageButton.setImageResource(resource)
		binding.imageButton.maxHeight = maxHeight ?: Int.MAX_VALUE
	}

	fun setPadding(padding: Int?) {
		binding.imageButton.setPadding(padding?.dp(context) ?: 0)
	}

	private object Style {
		const val SIZE = 44
		const val WIDE = 128
		const val WIDE_PADDING = 18
		const val WIDE_ROUNDING = 10
		const val RING = 3
		const val FOCUS_SCALE = 1.08f
		const val BUTTON = 0x29FFFFFF
		const val ACTIVE_ON_LIGHT = 0xFFB3202A.toInt()
	}

	companion object {
		@JvmStatic
		@Suppress("LongParameterList")
		fun create(
			context: Context,
			@DrawableRes icon: Int,
			maxHeight: Int? = null,
			padding: Int? = null,
			label: String? = null,
			onClickListener: OnClickListener
		) = TextUnderButton(context).apply {
			setLabel(label)
			setIcon(icon, maxHeight)
			setPadding(padding)
			setOnClickListener(onClickListener)
		}
	}
}
