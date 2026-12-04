package su.xash.engine.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import su.xash.engine.platform.CrashLogEntry
import su.xash.engine.platform.PlatformBridge
import su.xash.engine.shared.resources.Res
import su.xash.engine.shared.resources.crash_log_delete
import su.xash.engine.shared.resources.crash_logs_empty
import su.xash.engine.shared.resources.crash_send_to_developers
import su.xash.engine.shared.resources.crash_share
import su.xash.engine.ui.components.PlainPreferenceRow

@Composable
fun CrashLogsScreen(platform: PlatformBridge) {
	var logs by remember { mutableStateOf(platform.getCrashLogs()) }
	var selectedEntry by remember { mutableStateOf<CrashLogEntry?>(null) }

	LazyColumn(
		modifier = Modifier.fillMaxSize(),
		contentPadding = PaddingValues(vertical = 8.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp),
	) {
		if (logs.isEmpty()) {
			item {
				PlainPreferenceRow(
					title = stringResource(Res.string.crash_logs_empty),
					enabled = false,
				)
			}
		} else {
			items(logs, key = { it.id }) { entry ->
				PlainPreferenceRow(
					title = entry.formattedDate,
					summary = entry.dirName,
					onClick = { selectedEntry = entry },
				)
			}
		}
	}

	val current = selectedEntry
	if (current != null) {
		AlertDialog(
			onDismissRequest = { selectedEntry = null },
			title = { Text(current.dirName) },
			text = {
				Box(
					modifier = Modifier
						.heightIn(max = 360.dp)
						.verticalScroll(rememberScrollState())
						.horizontalScroll(rememberScrollState())
				) {
					Text(
						text = current.summary,
						fontFamily = FontFamily.Monospace,
						fontSize = 12.sp,
					)
				}
			},
			confirmButton = {
				TextButton(onClick = {
					platform.sendCrashByEmail(current)
					selectedEntry = null
				}) {
					Text(stringResource(Res.string.crash_send_to_developers))
				}
			},
			dismissButton = {
				TextButton(onClick = {
					platform.deleteCrashLog(current)
					logs = platform.getCrashLogs()
					selectedEntry = null
				}) {
					Text(stringResource(Res.string.crash_log_delete))
				}
				TextButton(onClick = {
					platform.shareCrash(current)
					selectedEntry = null
				}) {
					Text(stringResource(Res.string.crash_share))
				}
			},
		)
	}
}
