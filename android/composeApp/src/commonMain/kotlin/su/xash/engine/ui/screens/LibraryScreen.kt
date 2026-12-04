package su.xash.engine.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import su.xash.engine.platform.GameInfo
import su.xash.engine.platform.UiEvent
import su.xash.engine.ui.components.GameCard
import su.xash.engine.ui.library.LibraryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
	viewModel: LibraryViewModel,
	onOpenGameSettings: (GameInfo) -> Unit,
) {
	val games by viewModel.installedGames.collectAsState()
	val isReloading by viewModel.isReloading.collectAsState()
	val uiEvent by viewModel.uiEvent.collectAsState()

	LaunchedEffect(Unit) {
		viewModel.platform.ensurePermissionsOrPrompt {
			viewModel.reloadGames()
		}
	}

	PullToRefreshBox(
		isRefreshing = isReloading,
		onRefresh = { viewModel.reloadGames() },
		modifier = Modifier.fillMaxSize(),
	) {
		LazyColumn(
			modifier = Modifier.fillMaxSize(),
			contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
			verticalArrangement = Arrangement.spacedBy(8.dp),
		) {
			items(games, key = { it.basedirPath }) { game ->
				GameCard(
					game = game,
					showButtons = true,
					onLaunchClick = { viewModel.launchGame(game) },
					onSettingsClick = {
						viewModel.setSelectedGame(game)
						onOpenGameSettings(game)
					},
				)
			}
		}
	}

	when (val currentEvent = uiEvent) {
		is UiEvent.MessageDialog -> {
			AlertDialog(
				onDismissRequest = { viewModel.clearUiEvent() },
				title = { Text(currentEvent.title) },
				text = { Text(currentEvent.message) },
				confirmButton = {
					TextButton(onClick = { viewModel.clearUiEvent() }) {
						Text("OK")
					}
				},
			)
		}
		is UiEvent.LaunchError -> {
			AlertDialog(
				onDismissRequest = { viewModel.clearUiEvent() },
				title = { Text(currentEvent.title) },
				text = { Text(currentEvent.message) },
				confirmButton = {
					TextButton(onClick = { viewModel.clearUiEvent() }) {
						Text("OK")
					}
				},
			)
		}
		is UiEvent.ConfirmDialog -> {
			AlertDialog(
				onDismissRequest = { viewModel.clearUiEvent() },
				title = { Text(currentEvent.title) },
				text = { Text(currentEvent.message) },
				confirmButton = {
					TextButton(onClick = {
						viewModel.clearUiEvent()
						currentEvent.onConfirm()
					}) {
						Text(currentEvent.confirmLabel)
					}
				},
				dismissButton = {
					TextButton(onClick = { viewModel.clearUiEvent() }) {
						Text("Cancel")
					}
				},
			)
		}
		is UiEvent.DownloadProgress -> {
			AlertDialog(
				onDismissRequest = {
					currentEvent.onCancel?.invoke()
					viewModel.clearUiEvent()
				},
				title = { Text(currentEvent.title) },
				text = {
					Column(modifier = Modifier.fillMaxWidth()) {
						Text(currentEvent.status)
						Spacer(Modifier.height(16.dp))
						if (currentEvent.progress != null) {
							LinearProgressIndicator(
								progress = { currentEvent.progress },
								modifier = Modifier.fillMaxWidth(),
							)
						} else {
							LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
						}
					}
				},
				confirmButton = {},
				dismissButton = {
					TextButton(onClick = {
						currentEvent.onCancel?.invoke()
						viewModel.clearUiEvent()
					}) {
						Text("Cancel")
					}
				},
			)
		}
		null -> Unit
	}
}
