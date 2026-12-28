package org.jellyfin.androidtv.ui.navigation

/**
 * Emitted actions from the navigation repository.
 */
sealed interface NavigationAction {
	/**
	 * Navigate to the fragment in [destination].
	 */
	data class NavigateFragment(
		val destination: Destination.Fragment,
		val addToBackStack: Boolean,
		val replace: Boolean,
		val clear: Boolean,
		/** Leaves only the home screen underneath, whatever was open before. */
		val overHome: Boolean = false,
	) : NavigationAction

	/**
	 * Go back to the previous fragment manager state.
	 */
	data object GoBack : NavigationAction

	/**
	 * Go back to the home screen, however many pages are open.
	 */
	data object GoHome : NavigationAction

	/**
	 * Do nothing.
	 */
	data object Nothing : NavigationAction
}
