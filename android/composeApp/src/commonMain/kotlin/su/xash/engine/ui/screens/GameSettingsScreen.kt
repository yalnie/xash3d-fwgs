package su.xash.engine.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import su.xash.engine.shared.resources.Res
import su.xash.engine.shared.resources.downloaded_at
import su.xash.engine.shared.resources.game_settings_command_line
import su.xash.engine.shared.resources.game_settings_volume_buttons
import su.xash.engine.shared.resources.game_settings_yapb_bots
import su.xash.engine.shared.resources.source_branch
import su.xash.engine.shared.resources.source_commit
import su.xash.engine.shared.resources.source_repo
import su.xash.engine.ui.components.GameCard
import su.xash.engine.ui.components.SwitchPreferenceCard
import su.xash.engine.ui.components.TextPreferenceCard
import su.xash.engine.ui.library.LibraryViewModel
import su.xash.engine.ui.theme.HlOrange

@Composable
fun GameSettingsScreen(viewModel: LibraryViewModel) {
	val game by viewModel.selectedGame.collectAsState()
	val currentGame = game ?: return
	val platform = viewModel.platform

	var settings by remember(currentGame.dirName) {
		mutableStateOf(platform.getGameSettings(currentGame.dirName))
	}
	var showArgsDialog by remember { mutableStateOf(false) }

	Column(modifier = Modifier.fillMaxSize()) {
		GameCard(
			game = currentGame,
			showButtons = false,
			modifier = Modifier.padding(8.dp),
		)

		LazyColumn(
			modifier = Modifier.fillMaxSize(),
			contentPadding = PaddingValues(bottom = 8.dp),
			verticalArrangement = Arrangement.spacedBy(8.dp),
		) {
			item {
				TextPreferenceCard(
					title = stringResource(Res.string.game_settings_command_line),
					summary = settings.arguments,
					onClick = { showArgsDialog = true },
				)
			}

			if (platform.isAndroid) {
				item {
					SwitchPreferenceCard(
						title = stringResource(Res.string.game_settings_volume_buttons),
						checked = settings.useVolumeButtons,
						onCheckedChange = { checked ->
							platform.saveGameUseVolumeButtons(currentGame.dirName, checked)
							settings = settings.copy(useVolumeButtons = checked)
						},
					)
				}
			}

			if (currentGame.dirName.equals("cstrike", ignoreCase = true) ||
				currentGame.dirName.equals("czero", ignoreCase = true)
			) {
				item {
					SwitchPreferenceCard(
						title = stringResource(Res.string.game_settings_yapb_bots),
						checked = settings.enableYapbBots,
						onCheckedChange = { checked ->
							platform.saveGameEnableYapbBots(currentGame.dirName, checked)
							settings = settings.copy(enableYapbBots = checked)
						},
					)
				}
			}

			if (settings.sourceUrl != null || settings.sourceBranch != null || settings.sourceCommit != null) {
				item {
					TextPreferenceCard(
						title = stringResource(Res.string.source_repo),
						summary = settings.sourceUrl ?: "—",
						enabled = settings.sourceUrl != null,
						onClick = { settings.sourceUrl?.let { platform.openUrl(it) } },
					)
				}
				item {
					TextPreferenceCard(
						title = stringResource(Res.string.source_branch),
						summary = settings.sourceBranch ?: "—",
					)
				}
				item {
					TextPreferenceCard(
						title = stringResource(Res.string.source_commit),
						summary = settings.sourceCommit ?: "—",
						enabled = settings.sourceCommit != null && settings.sourceUrl != null,
						onClick = {
							val url = settings.sourceUrl
							val commit = settings.sourceCommit
							if (url != null && commit != null) {
								platform.openUrl("${url.trimEnd('/')}/commit/$commit")
							}
						},
					)
				}
				item {
					TextPreferenceCard(
						title = stringResource(Res.string.downloaded_at),
						summary = settings.downloadedAtMs?.toString() ?: "—",
					)
				}
			}
		}
	}

	if (showArgsDialog) {
		var draft by remember(settings.arguments) { mutableStateOf(settings.arguments) }
		AlertDialog(
			onDismissRequest = { showArgsDialog = false },
			title = { Text(stringResource(Res.string.game_settings_command_line)) },
			text = {
				TextField(
					value = draft,
					onValueChange = { draft = it },
					singleLine = true,
					colors = TextFieldDefaults.colors(
						focusedContainerColor = Color.Transparent,
						unfocusedContainerColor = Color.Transparent,
						focusedIndicatorColor = HlOrange,
						unfocusedIndicatorColor = MaterialTheme.colorScheme.onSurfaceVariant,
					),
					modifier = Modifier.fillMaxWidth(),
				)
			},
			confirmButton = {
				TextButton(onClick = {
					platform.saveGameArguments(currentGame.dirName, draft)
					settings = settings.copy(arguments = draft)
					showArgsDialog = false
				}) {
					Text("OK")
				}
			},
			dismissButton = {
				TextButton(onClick = { showArgsDialog = false }) {
					Text("Cancel")
				}
			},
		)
	}
}
