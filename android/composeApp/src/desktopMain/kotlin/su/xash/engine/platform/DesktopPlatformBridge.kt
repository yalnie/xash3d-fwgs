package su.xash.engine.platform

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import su.xash.engine.model.KmpBackgroundBitmap
import su.xash.engine.util.decodeImageBytes
import java.awt.Desktop
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.prefs.Preferences
import javax.swing.JFileChooser
import javax.swing.SwingUtilities

class DesktopPlatformBridge(
	private val onWindowVisibleChange: (Boolean) -> Unit = {},
) : PlatformBridge {

	private val rootPrefs: Preferences =
		Preferences.userRoot().node("su/xash/engine/app_preferences")
	private val downloader = DesktopGameLibDownloader()
	private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

	override val isAndroid: Boolean = false
	override val isCrashLogsSupported: Boolean = true
	override val isAutoUpdateEnabled: Boolean = false
	override val defaultGamePath: String
		get() = File(System.getProperty("user.home"), "xash").absolutePath

	private val crashHistoryDir: File
		get() = File(System.getProperty("user.home"), ".xash3d-fwgs/crashes/history")

	override fun getGamePath(): String =
		rootPrefs.get("game_path", null) ?: defaultGamePath

	override fun setGamePath(path: String?) {
		if (path == null) {
			rootPrefs.remove("game_path")
		} else {
			rootPrefs.put("game_path", path)
		}
		rootPrefs.flush()
	}

	override fun isDefaultGamePath(path: String): Boolean {
		return resolveFile(File(path)) == resolveFile(File(defaultGamePath))
	}

	override fun getUseIcons(): Boolean =
		rootPrefs.getBoolean("use_icons", false)

	override fun setUseIcons(value: Boolean) {
		rootPrefs.putBoolean("use_icons", value)
		rootPrefs.flush()
	}

	override fun checkPermissions(): Boolean = true

	override fun ensurePermissionsOrPrompt(onGranted: () -> Unit) {
		onGranted()
	}

	override fun pickGameDirectory(onOutcome: (PickDirOutcome) -> Unit) {
		SwingUtilities.invokeLater {
			val chooser = JFileChooser(File(getGamePath())).apply {
				fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
				isAcceptAllFileFilterUsed = false
				dialogTitle = "Game data location"
			}
			val result = chooser.showOpenDialog(null)
			if (result != JFileChooser.APPROVE_OPTION) {
				onOutcome(PickDirOutcome.Cancelled)
				return@invokeLater
			}
			val dir = chooser.selectedFile
			if (!dir.isDirectory) {
				onOutcome(PickDirOutcome.Error("The selected item is not a readable folder."))
				return@invokeLater
			}
			if (checkIfGamedir(dir) != null) {
				onOutcome(PickDirOutcome.Error("Select the folder that contains game folders (for example, valve or cstrike), not one of the game folders itself."))
				return@invokeLater
			}
			val hasGames = dir.listFiles()?.any { it.isDirectory && checkIfGamedir(it) != null } ?: false
			onOutcome(PickDirOutcome.Success(dir.absolutePath, hasGames))
		}
	}

	override suspend fun scanGames(rootPath: String, previous: List<GameInfo>): List<GameInfo> {
		val known = previous.associateBy { it.basedirPath }
		val root = File(rootPath)
		if (!root.exists()) {
			root.mkdirs()
		}
		val entries = root.listFiles() ?: return emptyList()
		val games = mutableListOf<GameInfo>()

		for (dir in entries) {
			currentCoroutineContext().ensureActive()
			if (!dir.isDirectory) continue
			val gameInfoFile = checkIfGamedir(dir) ?: continue
			games.add(loadGameInfo(dir, gameInfoFile, known[dir.absolutePath]))
		}
		return games.sortedBy { it.title.lowercase() }
	}

	private fun loadGameInfo(dir: File, gameInfoFile: File, previous: GameInfo?): GameInfo {
		var title = "Unknown Game"
		var iconName = "game.ico"

		runCatching {
			gameInfoFile.forEachLine { line ->
				val tokens = line.split(Regex("\\s+"), limit = 2)
				if (tokens.size >= 2) {
					val k = tokens[0]
					val v = tokens[1].trim().removeSurrounding("\"")
					if (k == "title" || k == "game") title = v
					if (k == "icon") iconName = v
				}
			}
		}

		val iconFile = File(dir, iconName)
		val iconSig = if (iconFile.isFile) {
			"${iconFile.absolutePath}:${iconFile.length()}:${iconFile.lastModified()}"
		} else {
			null
		}
		val icon: ImageBitmap? = if (iconSig != null) {
			if (previous != null && previous.iconSignature == iconSig) {
				previous.icon
			} else {
				runCatching { decodeImageBytes(iconFile.readBytes()) }.getOrNull()
			}
		} else {
			null
		}

		val coverSig = runCatching { computeBackgroundSignature(dir) }.getOrNull()
		val cover: ImageBitmap? = if (coverSig != null && previous != null && previous.coverSignature == coverSig) {
			previous.cover
		} else {
			runCatching { createBackground(dir) }.getOrNull()
		}

		return GameInfo(
			basedirPath = dir.absolutePath,
			dirName = dir.name,
			title = title,
			iconSignature = iconSig,
			coverSignature = coverSig,
			icon = icon,
			cover = cover,
		)
	}

	private fun findLayoutFile(dir: File): File? {
		val resourceDir = File(dir, "resource")
		return sequenceOf("HD_BackgroundLayout.txt", "BackgroundLayout.txt")
			.map { File(resourceDir, it) }
			.firstOrNull { it.exists() }
	}

	private fun computeBackgroundSignature(dir: File): String {
		val bgLayout = findLayoutFile(dir)
		val files = if (bgLayout == null) {
			KmpBackgroundBitmap.defaultTilePaths().map { File(dir, it) }
		} else {
			val layout = KmpBackgroundBitmap.parseLayoutText(bgLayout.readText())
			listOf(bgLayout) + layout.tiles.map { File(dir, it.relativePath) }
		}
		return files.joinToString("|") {
			"${it.absolutePath}:${it.exists()}:${it.length()}:${it.lastModified()}"
		}
	}

	private fun createBackground(dir: File): ImageBitmap? {
		val bgLayout = findLayoutFile(dir)
		val provider: (String) -> ByteArray? = { relPath ->
			val f = File(dir, relPath)
			if (f.isFile) f.readBytes() else null
		}
		return if (bgLayout == null) {
			KmpBackgroundBitmap.composeDefaultGrid(provider)
		} else {
			val layout = KmpBackgroundBitmap.parseLayoutText(bgLayout.readText())
			KmpBackgroundBitmap.composeFromLayout(layout, provider)
		}
	}

	override fun launchGame(game: GameInfo, onUiEvent: (UiEvent) -> Unit) {
		val gameDir = File(game.basedirPath)
		val baseDir = gameDir.parentFile ?: File(getGamePath())

		if (!downloader.isSupportedPlatform() || downloader.isDownloaded(gameDir)) {
			startEngineProcess(game, baseDir, onUiEvent)
			return
		}

		scope.launch {
			when (val lookup = downloader.lookupBuild(game.dirName)) {
				is DesktopGameLibDownloader.Lookup.Available -> {
					var downloadJob: Job? = null
					downloadJob = scope.launch {
						onUiEvent(
							UiEvent.DownloadProgress(
								title = "Downloading Game Libraries",
								status = "Downloading…",
								progress = null,
								onCancel = { downloadJob?.cancel() },
							)
						)
						val result = downloader.download(game.dirName, baseDir) { downloaded, total ->
							val pct = if (total > 0) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
							val status = if (total > 0) {
								"Downloading… ${formatSize(downloaded)} / ${formatSize(total)}"
							} else {
								"Downloading… ${formatSize(downloaded)}"
							}
							onUiEvent(
								UiEvent.DownloadProgress(
									title = "Downloading Game Libraries",
									status = status,
									progress = pct,
									onCancel = { downloadJob?.cancel() },
								)
							)
						}
						if (result.isSuccess) {
							startEngineProcess(game, baseDir, onUiEvent)
						} else {
							onUiEvent(
								UiEvent.MessageDialog(
									title = "Download Failed",
									message = result.exceptionOrNull()?.message
										?: "An error occurred while downloading game libraries.",
								)
							)
						}
					}
				}
				is DesktopGameLibDownloader.Lookup.NotInManifest -> {
					startEngineProcess(game, baseDir, onUiEvent)
				}
				is DesktopGameLibDownloader.Lookup.Error -> {
					onUiEvent(
						UiEvent.ConfirmDialog(
							title = "Cannot reach game library server",
							message = "Failed to download the build manifest:\n\n${lookup.cause.message ?: lookup.cause::class.simpleName}\n\nYou can launch the engine anyway, but it likely won't find the game DLLs.",
							confirmLabel = "Launch anyway",
							onConfirm = { startEngineProcess(game, baseDir, onUiEvent) },
						)
					)
				}
			}
		}
	}

	private fun startEngineProcess(game: GameInfo, baseDir: File, onUiEvent: (UiEvent) -> Unit) {
		val settings = getGameSettings(game.dirName)
		val exe = findXashExecutable(baseDir)

		if (exe == null) {
			val osName = System.getProperty("os.name").orEmpty()
			val expectedName = if (osName.contains("win", ignoreCase = true)) "xash3d.exe" else "xash3d"
			onUiEvent(
				UiEvent.LaunchError(
					title = "Engine not found",
					message = "Could not find $expectedName in ${baseDir.absolutePath} or system PATH."
				)
			)
			return
		}

		val args = mutableListOf(exe.absolutePath)
		if (game.dirName != "valve") {
			args += listOf("-game", game.dirName)
		}
		val extra = settings.arguments.trim()
		if (extra.isNotEmpty()) {
			args += extra.split(Regex("\\s+"))
		}

		scope.launch(Dispatchers.IO) {
			try {
				val process = ProcessBuilder(args).apply {
					directory(baseDir)
					environment()["XASH3D_BASEDIR"] = baseDir.absolutePath
					redirectErrorStream(true)
				}.start()

				onWindowVisibleChange(false)

				val output = runCatching {
					process.inputStream.bufferedReader().use { it.readText() }
				}.getOrDefault("")

				val exitCode = process.waitFor()
				if (exitCode != 0) {
					recordCrashLog(game, args, exitCode, output)
				}
				onWindowVisibleChange(true)
			} catch (e: Exception) {
				onWindowVisibleChange(true)
				onUiEvent(UiEvent.LaunchError("Launch failed", e.message ?: e::class.simpleName.orEmpty()))
			}
		}
	}

	private fun recordCrashLog(game: GameInfo, args: List<String>, exitCode: Int, output: String) {
		runCatching {
			val ts = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
			val entryDir = File(crashHistoryDir, "crash-$ts").apply { mkdirs() }

			val summary = buildString {
				append("Game: ").append(game.title).append(" (").append(game.dirName).append(")\n")
				append("Exit code: ").append(exitCode).append('\n')
				append("Command: ").append(args.joinToString(" ")).append('\n')
				append("\n--- System info ---\n")
				append("OS: ").append(System.getProperty("os.name")).append(" ")
					.append(System.getProperty("os.version")).append('\n')
				append("Arch: ").append(System.getProperty("os.arch")).append('\n')
				append("Java: ").append(System.getProperty("java.version")).append('\n')
				if (output.isNotBlank()) {
					append("\n--- Engine output ---\n")
					append(output.takeLast(16384))
				}
			}
			File(entryDir, "crash.log").writeText(summary)
		}
	}

	private fun findXashExecutable(baseDir: File): File? {
		val isWindows = System.getProperty("os.name").orEmpty().contains("win", ignoreCase = true)
		val names = if (isWindows) listOf("xash3d.exe", "xash.exe") else listOf("xash3d", "xash")
		val searchDirs = buildList {
			add(baseDir)
			System.getProperty("compose.application.resources.dir")?.let { resDir ->
				if (resDir.isNotBlank()) {
					val f = File(resDir)
					add(f)
					f.parentFile?.let { add(it) }
				}
			}
			add(File(System.getProperty("user.dir")))
			System.getenv("PATH")?.split(File.pathSeparator)?.forEach { p ->
				if (p.isNotBlank()) add(File(p))
			}
		}
		for (dir in searchDirs) {
			for (name in names) {
				val candidate = File(dir, name)
				if (candidate.isFile && (isWindows || candidate.canExecute())) {
					return candidate
				}
			}
		}
		return null
	}

	private fun gamePrefs(gameDirName: String): Preferences =
		Preferences.userRoot().node("su/xash/engine/games/$gameDirName")

	override fun getGameSettings(gameDirName: String): GameSettingsData {
		val p = gamePrefs(gameDirName)
		val source = downloader.getSourceInfo(gameDirName)
		val downloadedAt = downloader.getDownloadTime(gameDirName).takeIf { it > 0L }
		return GameSettingsData(
			arguments = p.get("arguments", "-console -log"),
			useVolumeButtons = p.getBoolean("use_volume_buttons", false),
			enableYapbBots = p.getBoolean("enable_yapb_bots", true),
			separateLibraries = p.getBoolean("separate_libraries", false),
			packageName = getAppPackageName(),
			sourceUrl = source?.url,
			sourceBranch = source?.branch,
			sourceCommit = source?.commit,
			downloadedAtMs = downloadedAt,
		)
	}

	override fun saveGameArguments(gameDirName: String, args: String) {
		gamePrefs(gameDirName).apply {
			put("arguments", args)
			flush()
		}
	}

	override fun saveGameUseVolumeButtons(gameDirName: String, enabled: Boolean) {
		gamePrefs(gameDirName).apply {
			putBoolean("use_volume_buttons", enabled)
			flush()
		}
	}

	override fun saveGameEnableYapbBots(gameDirName: String, enabled: Boolean) {
		gamePrefs(gameDirName).apply {
			putBoolean("enable_yapb_bots", enabled)
			flush()
		}
	}

	override fun saveGameSeparateLibraries(gameDirName: String, enabled: Boolean) {
		gamePrefs(gameDirName).apply {
			putBoolean("separate_libraries", enabled)
			flush()
		}
	}

	override fun getAppName(): String = "Xash3D FWGS"

	override fun getAppPackageName(): String = "su.xash.engine"

	override fun openUrl(url: String) {
		runCatching {
			if (Desktop.isDesktopSupported()) {
				Desktop.getDesktop().browse(URI(url))
			}
		}
	}

	override fun getCrashLogs(): List<CrashLogEntry> {
		val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
		return crashHistoryDir.listFiles()
			?.filter { it.isDirectory }
			?.sortedByDescending { it.lastModified() }
			?.map { dir ->
				val logFile = File(dir, "crash.log")
				val summary = if (logFile.isFile) logFile.readText() else ""
				CrashLogEntry(
					id = dir.absolutePath,
					dirName = dir.name,
					formattedDate = fmt.format(Date(dir.lastModified())),
					summary = summary,
				)
			}
			?: emptyList()
	}

	override fun deleteCrashLog(entry: CrashLogEntry) {
		File(entry.id).deleteRecursively()
	}

	override fun sendCrashByEmail(entry: CrashLogEntry) {
		runCatching {
			if (Desktop.isDesktopSupported()) {
				val subject = URLEncoder.encode("Xash3D FWGS crash report", "UTF-8").replace("+", "%20")
				val body = URLEncoder.encode(entry.summary.take(1500), "UTF-8").replace("+", "%20")
				Desktop.getDesktop().mail(URI("mailto:?subject=$subject&body=$body"))
			}
		}
	}

	override fun shareCrash(entry: CrashLogEntry) {
		runCatching {
			if (Desktop.isDesktopSupported()) {
				Desktop.getDesktop().open(File(entry.id))
			}
		}
	}

	override fun checkForUpdatesManually() = Unit
	override fun onAppStarted() = Unit

	private fun formatSize(bytes: Long): String {
		if (bytes < 1024) return "$bytes B"
		val kb = bytes / 1024.0
		if (kb < 1024) return "%.1f KB".format(kb)
		val mb = kb / 1024.0
		return "%.1f MB".format(mb)
	}

	private fun checkIfGamedir(gamedir: File): File? {
		return gamedir.listFiles()?.firstOrNull {
			it.isFile && (it.name.equals("liblist.gam", ignoreCase = true) ||
				it.name.equals("gameinfo.txt", ignoreCase = true))
		}
	}

	private fun resolveFile(file: File): File = try {
		file.canonicalFile
	} catch (_: IOException) {
		file.absoluteFile
	}
}
