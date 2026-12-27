package org.jellyfin.androidtv.util

import android.content.Context
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.SubMenu
import android.view.View
import androidx.annotation.GravityInt
import org.jellyfin.androidtv.betts.BettsMenu

class MenuBuilder(
	private val menu: Menu
) {
	fun item(
		title: String,
		onClick: () -> Unit
	): MenuItem = menu.add(title).apply {
		setOnMenuItemClickListener {
			onClick()
			true
		}
	}

	fun subMenu(title: String, init: MenuBuilder.() -> Unit): SubMenu = menu.addSubMenu(title).apply {
		MenuBuilder(this).init()
	}
}

fun popupMenu(
	context: Context,
	anchor: View,
	@GravityInt gravity: Int = Gravity.NO_GRAVITY,
	init: MenuBuilder.() -> Unit
): BettsMenu = BettsMenu(context, anchor, gravity).apply {
	MenuBuilder(menu).init()
}

fun BettsMenu.showIfNotEmpty() = if (menu.hasVisibleItems()) {
	show()
	true
} else false
