package org.jellyfin.androidtv.betts

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.list.LocalRowSelected

/** The icon of a settings page. Its tile fills with the look's color when the row is selected. */
@Suppress("MagicNumber")
@Composable
fun BettsSettingsIcon(@DrawableRes icon: Int) = Box(
	contentAlignment = Alignment.Center,
	modifier = Modifier
		.size(36.dp)
		.background(if (LocalRowSelected.current) BettsLooks.colors.lamp else Color(0x1FFFFFFF), RoundedCornerShape(11.dp)),
) { Icon(painterResource(icon), contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp)) }
