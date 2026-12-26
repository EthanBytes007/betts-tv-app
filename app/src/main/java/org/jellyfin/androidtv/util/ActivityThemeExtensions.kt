package org.jellyfin.androidtv.util

import org.jellyfin.androidtv.betts.BettsSeason
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.preference.constant.AppTheme
import org.koin.android.ext.android.inject
import timber.log.Timber

/**
 * Getter to get the style resource for a given theme.
 */
private val AppTheme.style
	get() = when (this) {
		AppTheme.BETTS ->
			if (BettsSeason.now() == BettsSeason.THEATRE) R.style.Theme_Jellyfin_Betts
			else R.style.Theme_Jellyfin_Betts_Holiday
		AppTheme.DARK -> R.style.Theme_Jellyfin
		AppTheme.EMERALD -> R.style.Theme_Jellyfin_Emerald
		AppTheme.MUTED_PURPLE -> R.style.Theme_Jellyfin_MutedPurple
	}

/**
 * Private view model for the [applyTheme] extension to store the currently set theme.
 */
class ThemeViewModel : ViewModel() {
	var style: Int? = null
}

/**
 * Extension function to set the theme. Should be called in [FragmentActivity.onCreate] and
 * [FragmentActivity.onResume]. It recreates the activity when the theme changed after it was set.
 * Do not call during resume if the activity may not be recreated (like in the video player).
 */
fun FragmentActivity.applyTheme() {
	val viewModel by viewModels<ThemeViewModel>()
	val userPreferences by inject<UserPreferences>()
	val theme = userPreferences[UserPreferences.appTheme]

	if (viewModel.style != theme.style) {
		if (viewModel.style != null) {
			Timber.i("Recreating activity to apply theme")
			viewModel.style = null
			recreate()
		} else {
			Timber.i("Applying theme $theme")
			viewModel.style = theme.style
			setTheme(theme.style)
		}
	}
}
