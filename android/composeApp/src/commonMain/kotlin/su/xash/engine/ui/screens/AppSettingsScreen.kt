package su.xash.engine.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import su.xash.engine.platform.PickDirOutcome
import su.xash.engine.shared.resources.Res
import su.xash.engine.shared.resources.check_updates
import su.xash.engine.shared.resources.crash_logs
import su.xash.engine.shared.resources.game_data_location
import su.xash.engine.shared.resources.game_data_location_empty_message
import su.xash.engine.shared.resources.game_data_location_empty_title
import su.xash.engine.shared.resources.game_data_location_use_anyway
import su.xash.engine.shared.resources.preferences_use_icons
import su.xash.engine.ui.components.GamePathPreferenceCard
import su.xash.engine.ui.components.PlainPreferenceRow
import su.xash.engine.ui.components.SwitchPreferenceCard
import su.xash.engine.ui.library.LibraryViewModel

@Composable
fun AppSettingsScreen(
	viewModel: LibraryViewModel,
	onOpenCrashLogs: () -> Unit,
) {
	val platform = viewModel.platform
	var gamePath by remember { mutableStateOf(platform.getGamePath()) }
	var useIcons by remember { mutableStateOf(platform.getUseIcons()) }
	var errorMessage by remember { mutableStateOf<String?>(null) }
	var pendingEmptyPath by remember { mutableStateOf<String?>(null) }

	val isCustomPath = !platform.isDefaultGamePath(gamePath)

	fun applyGamePath(path: String?) {
		if (path != null && platform.isDefaultGamePath(path)) {
			platform.setGamePath(null)
		} else {
			platform.setGamePath(path)
		}
		gamePath = platform.getGamePath()
		viewModel.reloadGames()
	}

	LazyColumn(
		modifier = Modifier.fillMaxSize(),
		contentPadding = PaddingValues(vertical = 8.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp),
	) {
		item {
			GamePathPreferenceCard(
				title = stringResource(Res.string.game_data_location),
				summary = gamePath,
				isResetEnabled = isCustomPath,
				onClick = {
					platform.pickGameDirectory { outcome ->
						when (outcome) {
							is PickDirOutcome.Success -> {
								if (outcome.hasGames) {
									applyGamePath(outcome.path)
								} else {
									pendingEmptyPath = outcome.path
								}
							}
							is PickDirOutcome.Error -> errorMessage = outcome.message
							PickDirOutcome.Cancelled -> Unit
						}
					}
				},
				onResetClick = { applyGamePath(null) },
			)
		}

		item {
			SwitchPreferenceCard(
				title = stringResource(Res.string.preferences_use_icons),
				checked = useIcons,
				onCheckedChange = { checked ->
					platform.setUseIcons(checked)
					useIcons = checked
				},
			)
		}

		if (platform.isCrashLogsSupported) {
			item {
				PlainPreferenceRow(
					title = stringResource(Res.string.crash_logs),
					onClick = onOpenCrashLogs,
				)
			}
		}

		if (platform.isAutoUpdateEnabled) {
			item {
				PlainPreferenceRow(
					title = stringResource(Res.string.check_updates),
					onClick = { platform.checkForUpdatesManually() },
				)
			}
		}
	}

	val err = errorMessage
	if (err != null) {
		AlertDialog(
			onDismissRequest = { errorMessage = null },
			title = { Text(stringResource(Res.string.game_data_location)) },
			text = { Text(err) },
			confirmButton = {
				TextButton(onClick = { errorMessage = null }) {
					Text("OK")
				}
			},
		)
	}

	val emptyPath = pendingEmptyPath
	if (emptyPath != null) {
		AlertDialog(
			onDismissRequest = { pendingEmptyPath = null },
			title = { Text(stringResource(Res.string.game_data_location_empty_title)) },
			text = { Text(stringResource(Res.string.game_data_location_empty_message)) },
			confirmButton = {
				TextButton(onClick = {
					applyGamePath(emptyPath)
					pendingEmptyPath = null
				}) {
					Text(stringResource(Res.string.game_data_location_use_anyway))
				}
			},
			dismissButton = {
				TextButton(onClick = { pendingEmptyPath = null }) {
					Text("Cancel")
				}
			},
		)
	}
}
