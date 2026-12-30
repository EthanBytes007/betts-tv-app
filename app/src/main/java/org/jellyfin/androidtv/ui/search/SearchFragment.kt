package org.jellyfin.androidtv.ui.search

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import androidx.fragment.compose.content
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.betts.BettsCards
import org.jellyfin.androidtv.betts.BettsLoading
import org.jellyfin.androidtv.betts.BettsRecentSearches
import org.jellyfin.androidtv.betts.BettsRow
import org.jellyfin.androidtv.betts.BettsRowName
import org.jellyfin.androidtv.betts.BettsVoice
import org.jellyfin.androidtv.betts.cardToSelect
import org.jellyfin.androidtv.data.service.BackgroundService
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.button.Button
import org.jellyfin.androidtv.ui.search.composable.SearchTextInput
import org.jellyfin.androidtv.ui.search.composable.SearchVoiceInput
import org.jellyfin.androidtv.ui.shared.toolbar.MainToolbar
import org.jellyfin.androidtv.ui.shared.toolbar.MainToolbarActiveButton
import org.jellyfin.androidtv.util.speech.rememberSpeechRecognizerAvailability
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf
import timber.log.Timber

class SearchFragment : Fragment() {
	companion object {
		const val EXTRA_QUERY = "query"
	}

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?
	) = content { SearchPage(arguments?.getString(EXTRA_QUERY)?.trim().orEmpty()) }
}

private fun typed(text: String) = TextFieldValue(text, TextRange(text.length))

@Suppress("LongMethod")
@Composable
private fun SearchPage(startQuery: String) {
	val context = LocalContext.current
	val viewModel = koinViewModel<SearchViewModel>()
	val delegate = koinInject<SearchFragmentDelegate> { parametersOf(context) }
	val recentSearches = koinInject<BettsRecentSearches>()
	val background = koinInject<BackgroundService>()

	val state by viewModel.state.collectAsState()
	val newest by viewModel.newest.collectAsState()
	var recent by remember { mutableStateOf(recentSearches.all) }
	var query by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(typed(startQuery)) }

	// The card that was opened, to come back to it
	var opened by rememberSaveable { mutableStateOf<String?>(null) }
	// Someone is done typing or came back, so the selection goes to the results as soon as they're there
	var waiting by remember { mutableStateOf(opened != null || query.text.isNotBlank()) }
	var select by remember { mutableStateOf<String?>(null) }

	val field = remember { FocusRequester() }
	val parking = remember { FocusRequester() }
	val message = remember { FocusRequester() }

	val scope = rememberCoroutineScope()
	var listening by remember { mutableStateOf(false) }
	val hasVoice = rememberSpeechRecognizerAvailability()
	val startsWithVoice = remember { hasVoice && BettsVoice.asked }

	val blank = query.text.isBlank()
	val justAdded = stringResource(R.string.betts_just_added)
	val rows = when {
		blank -> listOf(BettsRow(justAdded, newest.orEmpty()))
		else -> state.groups.map { BettsRow(stringResource(it.labelRes), it.items) }
	}.filter { it.items.isNotEmpty() }
	val shownFor = if (blank) "" else state.query
	val list = remember(shownFor) { LazyListState() }
	val showRecent = blank && recent.isNotEmpty()

	fun change(new: TextFieldValue) {
		if (new.text != query.text) {
			opened = null
			waiting = false
		}
		query = new
	}

	fun submit() {
		if (query.text.isBlank()) return
		viewModel.searchImmediately(query.text)
		waiting = true
		// The selection has to leave the field right away, or some TVs keep their keyboard on the screen
		parking.requestFocus()
	}

	fun searchFor(text: String) {
		change(typed(text))
		submit()
	}

	// Also runs when someone comes back while the page was still there, which happens when it had no time to close
	val lifecycle = LocalLifecycleOwner.current.lifecycle
	LaunchedEffect(lifecycle) {
		// Without voice input the button only opens the page
		if (!hasVoice) BettsVoice.asked = false
		var first = true
		lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
			Timber.i("Search opens, first $first, waiting $waiting, opened $opened")
			recent = recentSearches.all
			if (query.text.isNotBlank()) viewModel.searchImmediately(query.text)
			if (opened != null) waiting = true
			if (waiting) parking.requestFocus() else if (first && !startsWithVoice) field.requestFocus()
			first = false
		}
	}

	LaunchedEffect(waiting, state, newest, query.text) {
		if (!waiting) return@LaunchedEffect
		if (if (blank) newest == null else state.loading || state.query != query.text.trim()) return@LaunchedEffect

		val target = cardToSelect(rows, opened)
		when {
			target != null -> {
				if (!blank) {
					recentSearches.add(state.query)
					recent = recentSearches.all
				}
				list.scrollToItem(target.first + if (showRecent) 1 else 0)
				select = target.second
			}

			blank -> {
				field.requestFocus()
				waiting = false
			}

			else -> {
				withFrameNanos { }
				message.requestFocus()
				waiting = false
			}
		}
	}

	Column {
		MainToolbar(MainToolbarActiveButton.Search)

		Row(
			horizontalArrangement = Arrangement.spacedBy(12.dp),
			verticalAlignment = Alignment.CenterVertically,
			modifier = Modifier
				.onFocusChanged { if (it.hasFocus) background.clearBackgrounds() }
				.focusRestorer(field)
				.focusGroup()
				.padding(horizontal = 48.dp)
		) {
			if (hasVoice) {
				LaunchedEffect(Unit) { viewModel.loadTitles() }
				SearchVoiceInput(
					onQueryChange = { change(typed(it)) },
					onHeard = { guesses -> scope.launch { searchFor(viewModel.understand(guesses)) } },
					onListening = { listening = it },
					likely = viewModel::likelyTitles,
				)
			}

			SearchTextInput(
				query = query,
				loading = state.loading,
				hint = stringResource(if (listening) R.string.betts_listening else R.string.betts_search_hint),
				onQueryChange = {
					val new = it.text != query.text
					change(it)
					if (new) viewModel.searchDebounced(it.text)
				},
				onQuerySubmit = ::submit,
				onVoice = if (hasVoice) ({ BettsVoice.asked = true }) else null,
				modifier = Modifier
					.weight(1f)
					.focusRequester(field),
			)
		}

		// Holds the selection until there is something to select
		Box(
			Modifier
				.size(1.dp)
				.focusRequester(parking)
				.focusProperties { canFocus = waiting }
				.focusable()
		)

		when {
			!blank && state.failed -> Message(
				title = stringResource(R.string.betts_search_failed),
				tip = stringResource(R.string.betts_search_failed_tip),
				button = stringResource(R.string.betts_try_again),
				focusRequester = message,
				onClick = ::submit,
			)

			!blank && rows.isEmpty() && (state.loading || state.query.isEmpty()) || blank && newest == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
				BettsLoading(Modifier.size(76.dp))
			}

			!blank && rows.isEmpty() -> Message(
				title = stringResource(R.string.betts_nothing_found, state.query),
				tip = stringResource(R.string.betts_nothing_found_tip),
				button = stringResource(R.string.betts_change_search),
				focusRequester = message,
				onClick = { field.requestFocus() },
			)

			else -> key(shownFor) {
				LazyColumn(
					state = list,
					contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp),
					verticalArrangement = Arrangement.spacedBy(18.dp),
					modifier = Modifier.fillMaxSize().focusGroup(),
				) {
					if (showRecent) item(key = "recent") {
						Recent(
							searches = recent,
							onSearch = ::searchFor,
							onClear = {
								recentSearches.clear()
								recent = emptyList()
								waiting = true
								parking.requestFocus()
							},
						)
					}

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
								if (!blank) recentSearches.add(state.query)
								delegate.open(item)
							},
						)
					}
				}
			}
		}
	}
}

@Composable
private fun Recent(searches: List<String>, onSearch: (String) -> Unit, onClear: () -> Unit) = Column {
	val first = remember { FocusRequester() }
	BettsRowName(stringResource(R.string.betts_recent_searches))
	LazyRow(
		contentPadding = PaddingValues(horizontal = 48.dp),
		horizontalArrangement = Arrangement.spacedBy(10.dp),
		modifier = Modifier.focusRestorer(first).focusGroup(),
	) {
		items(searches) { search ->
			Button(onClick = { onSearch(search) }, modifier = if (search == searches.first()) Modifier.focusRequester(first) else Modifier) {
				Icon(ImageVector.vectorResource(R.drawable.ic_time), contentDescription = null, modifier = Modifier.size(16.dp))
				Spacer(Modifier.width(8.dp))
				Text(search, maxLines = 1)
			}
		}
		item { Button(onClick = onClear) { Text(stringResource(R.string.betts_clear), maxLines = 1) } }
	}
}

@Suppress("MagicNumber")
@Composable
private fun Message(title: String, tip: String, button: String, focusRequester: FocusRequester, onClick: () -> Unit) = Column(
	horizontalAlignment = Alignment.CenterHorizontally,
	modifier = Modifier.fillMaxSize().padding(top = 64.dp),
) {
	Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.W600)
	Spacer(Modifier.height(8.dp))
	Text(tip, color = Color(0xB3FFFFFF), fontSize = 15.sp)
	Spacer(Modifier.height(20.dp))
	Button(onClick = onClick, modifier = Modifier.focusRequester(focusRequester)) { Text(button, fontWeight = FontWeight.W600) }
}
