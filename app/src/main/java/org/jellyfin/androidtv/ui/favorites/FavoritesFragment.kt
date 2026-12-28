package org.jellyfin.androidtv.ui.favorites

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import androidx.fragment.compose.content
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import org.jellyfin.androidtv.betts.BettsCards
import org.jellyfin.androidtv.betts.BettsLoading
import org.jellyfin.androidtv.betts.cardToSelect
import org.jellyfin.androidtv.data.service.BackgroundService
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.button.Button
import org.jellyfin.androidtv.ui.search.SearchFragmentDelegate
import org.jellyfin.androidtv.ui.shared.toolbar.MainToolbar
import org.jellyfin.androidtv.ui.shared.toolbar.MainToolbarActiveButton
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf

/** Everything someone marked with a heart, one row for each kind, as on the website. */
class FavoritesFragment : Fragment() {
	override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?) = content { FavoritesPage() }
}

@Suppress("LongMethod")
@Composable
private fun FavoritesPage() {
	val context = LocalContext.current
	val viewModel = koinViewModel<FavoritesViewModel>()
	val delegate = koinInject<SearchFragmentDelegate> { parametersOf(context) }
	val background = koinInject<BackgroundService>()
	val state by viewModel.state.collectAsState()

	// The card that was opened, to come back to it
	var opened by rememberSaveable { mutableStateOf<String?>(null) }
	var waiting by remember { mutableStateOf(true) }
	var select by remember { mutableStateOf<String?>(null) }
	val parking = remember { FocusRequester() }
	val again = remember { FocusRequester() }
	val list = rememberLazyListState()

	val lifecycle = LocalLifecycleOwner.current.lifecycle
	LaunchedEffect(lifecycle) {
		var first = true
		lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
			if (first) background.clearBackgrounds()
			// A title can have lost its heart while it was open
			viewModel.load()
			if (first || opened != null) {
				waiting = true
				parking.requestFocus()
			}
			first = false
		}
	}

	LaunchedEffect(waiting, state) {
		val rows = state.rows
		if (!waiting || rows == null) return@LaunchedEffect
		val target = cardToSelect(rows, opened)
		if (target != null) {
			list.scrollToItem(target.first)
			select = target.second
		} else {
			if (state.failed) again.requestFocus()
			waiting = false
		}
	}

	Column {
		MainToolbar(MainToolbarActiveButton.Favorites)

		// Holds the selection until there is something to select
		Box(Modifier.size(1.dp).focusRequester(parking).focusProperties { canFocus = waiting }.focusable())

		val rows = state.rows
		when {
			rows == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { BettsLoading(Modifier.size(76.dp)) }

			rows.isEmpty() -> Column(
				horizontalAlignment = Alignment.CenterHorizontally,
				modifier = Modifier.fillMaxSize().padding(top = 96.dp),
			) {
				Text(if (state.failed) "Favorites can’t be loaded right now" else "No favorites yet", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.W600)
				Spacer(Modifier.height(8.dp))
				Text(
					if (state.failed) "The server didn’t answer. Try again in a moment." else "Press the heart on a movie or show to keep it here.",
					color = Color(0xB3FFFFFF),
					fontSize = 15.sp,
				)
				if (state.failed) {
					Spacer(Modifier.height(20.dp))
					Button(onClick = { viewModel.load() }, modifier = Modifier.focusRequester(again)) { Text("Try again", fontWeight = FontWeight.W600) }
				}
			}

			else -> LazyColumn(
				state = list,
				contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp),
				verticalArrangement = Arrangement.spacedBy(18.dp),
				modifier = Modifier.fillMaxSize().focusGroup(),
			) {
				items(rows, key = { it.name }) { row ->
					BettsCards(
						row = row,
						select = select,
						onSelected = {
							select = null
							opened = null
							waiting = false
						},
						onFocus = background::setBackground,
						onOpen = { item, card ->
							opened = card
							delegate.open(item)
						},
					)
				}
			}
		}
	}
}
