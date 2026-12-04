package su.xash.engine.platform

import androidx.compose.ui.graphics.ImageBitmap

data class GameInfo(
	val basedirPath: String,
	val dirName: String,
	val title: String,
	val iconSignature: String? = null,
	val coverSignature: String? = null,
	val icon: ImageBitmap? = null,
	val cover: ImageBitmap? = null,
)

data class GameSettingsData(
	val arguments: String = "-console -log",
	val useVolumeButtons: Boolean = false,
	val enableYapbBots: Boolean = true,
	val separateLibraries: Boolean = false,
	val packageName: String = "",
	val clientPackage: String = "",
	val serverPackage: String = "",
	val sourceUrl: String? = null,
	val sourceBranch: String? = null,
	val sourceCommit: String? = null,
	val downloadedAtMs: Long? = null,
)

data class CrashLogEntry(
	val id: String,
	val dirName: String,
	val formattedDate: String,
	val summary: String,
)

sealed interface PickDirOutcome {
	data class Success(val path: String, val hasGames: Boolean) : PickDirOutcome
	data class Error(val message: String) : PickDirOutcome
	data object Cancelled : PickDirOutcome
}

sealed interface UiEvent {
	data class MessageDialog(val title: String, val message: String) : UiEvent
	data class LaunchError(val title: String, val message: String) : UiEvent
	data class ConfirmDialog(
		val title: String,
		val message: String,
		val confirmLabel: String,
		val onConfirm: () -> Unit,
	) : UiEvent
	data class DownloadProgress(
		val title: String,
		val status: String,
		val progress: Float?, // null = indeterminate
		val onCancel: (() -> Unit)? = null,
	) : UiEvent
}

interface PlatformBridge {
	val isAndroid: Boolean
	val isCrashLogsSupported: Boolean
	val isAutoUpdateEnabled: Boolean
	val defaultGamePath: String

	fun getGamePath(): String
	fun setGamePath(path: String?)
	fun isDefaultGamePath(path: String): Boolean

	fun getUseIcons(): Boolean
	fun setUseIcons(value: Boolean)

	fun checkPermissions(): Boolean
	fun ensurePermissionsOrPrompt(onGranted: () -> Unit)

	fun pickGameDirectory(onOutcome: (PickDirOutcome) -> Unit)

	suspend fun scanGames(rootPath: String, previous: List<GameInfo>): List<GameInfo>

	fun launchGame(game: GameInfo, onUiEvent: (UiEvent) -> Unit)

	fun getGameSettings(gameDirName: String): GameSettingsData
	fun saveGameArguments(gameDirName: String, args: String)
	fun saveGameUseVolumeButtons(gameDirName: String, enabled: Boolean)
	fun saveGameEnableYapbBots(gameDirName: String, enabled: Boolean)
	fun saveGameSeparateLibraries(gameDirName: String, enabled: Boolean)

	fun getAppName(): String
	fun getAppPackageName(): String
	fun openUrl(url: String)

	fun getCrashLogs(): List<CrashLogEntry>
	fun deleteCrashLog(entry: CrashLogEntry)
	fun sendCrashByEmail(entry: CrashLogEntry)
	fun shareCrash(entry: CrashLogEntry)

	fun checkForUpdatesManually()
	fun onAppStarted()
}
