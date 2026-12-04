@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package su.xash.engine.platform

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.stringWithContentsOfFile
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeFolder
import platform.darwin.NSObject
import platform.posix.memcpy
import su.xash.engine.model.KmpBackgroundBitmap
import su.xash.engine.util.decodeImageBytes

class IosPlatformBridge(
	private val onLaunchEngine: ((basedirPath: String, dirName: String, args: String) -> Unit)? = null
) : PlatformBridge {

	private val defaults = NSUserDefaults.standardUserDefaults
	private val fileManager = NSFileManager.defaultManager

	private var activePickerDelegate: NSObject? = null

	override val isAndroid: Boolean = false
	override val isCrashLogsSupported: Boolean = false
	override val isAutoUpdateEnabled: Boolean = false

	override val defaultGamePath: String
		get() {
			val urls = fileManager.URLsForDirectory(NSDocumentDirectory, NSUserDomainMask)
			val docUrl = urls.firstOrNull() as? NSURL
			val base = docUrl?.path ?: ""
			return "$base/xash"
		}

	override fun getGamePath(): String =
		defaults.stringForKey("app_preferences.game_path") ?: defaultGamePath

	override fun setGamePath(path: String?) {
		if (path == null) {
			defaults.removeObjectForKey("app_preferences.game_path")
		} else {
			defaults.setObject(path, forKey = "app_preferences.game_path")
		}
		defaults.synchronize()
	}

	override fun isDefaultGamePath(path: String): Boolean =
		path.trimEnd('/') == defaultGamePath.trimEnd('/')

	override fun getUseIcons(): Boolean =
		defaults.boolForKey("app_preferences.use_icons")

	override fun setUseIcons(value: Boolean) {
		defaults.setBool(value, forKey = "app_preferences.use_icons")
		defaults.synchronize()
	}

	override fun checkPermissions(): Boolean = true

	override fun ensurePermissionsOrPrompt(onGranted: () -> Unit) {
		onGranted()
	}

	override fun pickGameDirectory(onOutcome: (PickDirOutcome) -> Unit) {
		val rootVc = UIApplication.sharedApplication.keyWindow?.rootViewController
		if (rootVc == null) {
			onOutcome(PickDirOutcome.Error("Unable to present folder picker."))
			return
		}
		val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeFolder))
		val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
			override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
				activePickerDelegate = null
				val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
				val path = url?.path
				if (path == null) {
					onOutcome(PickDirOutcome.Cancelled)
					return
				}
				url.startAccessingSecurityScopedResource()
				if (checkIfGamedir(path) != null) {
					onOutcome(PickDirOutcome.Error("Select the folder that contains game folders (for example, valve or cstrike), not one of the game folders itself."))
					return
				}
				val children = listDirectory(path)
				val hasGames = children.any { isDirectory("$path/$it") && checkIfGamedir("$path/$it") != null }
				onOutcome(PickDirOutcome.Success(path, hasGames))
			}

			override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
				activePickerDelegate = null
				onOutcome(PickDirOutcome.Cancelled)
			}
		}
		activePickerDelegate = delegate
		picker.delegate = delegate
		rootVc.presentViewController(picker, animated = true, completion = null)
	}

	override suspend fun scanGames(rootPath: String, previous: List<GameInfo>): List<GameInfo> {
		val known = previous.associateBy { it.basedirPath }
		if (!fileManager.fileExistsAtPath(rootPath)) {
			fileManager.createDirectoryAtPath(rootPath, withIntermediateDirectories = true, attributes = null, error = null)
		}
		val entries = listDirectory(rootPath)
		val games = mutableListOf<GameInfo>()
		for (name in entries) {
			val dirPath = "$rootPath/$name"
			if (!isDirectory(dirPath)) continue
			val gameInfoPath = checkIfGamedir(dirPath) ?: continue
			games.add(loadGameInfo(dirPath, name, gameInfoPath, known[dirPath]))
		}
		return games.sortedBy { it.title.lowercase() }
	}

	private fun loadGameInfo(
		dirPath: String,
		dirName: String,
		gameInfoPath: String,
		previous: GameInfo?
	): GameInfo {
		var title = "Unknown Game"
		var iconName = "game.ico"

		readTextFile(gameInfoPath)?.lineSequence()?.forEach { line ->
			val tokens = line.split(Regex("\\s+"), limit = 2)
			if (tokens.size >= 2) {
				val k = tokens[0]
				val v = tokens[1].trim().removeSurrounding("\"")
				if (k == "title" || k == "game") title = v
				if (k == "icon") iconName = v
			}
		}

		val iconPath = "$dirPath/$iconName"
		val iconSig = if (fileManager.fileExistsAtPath(iconPath)) iconPath else null
		val icon: ImageBitmap? = if (iconSig != null) {
			if (previous != null && previous.iconSignature == iconSig) {
				previous.icon
			} else {
				readBytes(iconPath)?.let { decodeImageBytes(it) }
			}
		} else {
			null
		}

		val coverSig = computeBackgroundSignature(dirPath)
		val cover: ImageBitmap? = if (coverSig != null && previous != null && previous.coverSignature == coverSig) {
			previous.cover
		} else {
			createBackground(dirPath)
		}

		return GameInfo(
			basedirPath = dirPath,
			dirName = dirName,
			title = title,
			iconSignature = iconSig,
			coverSignature = coverSig,
			icon = icon,
			cover = cover,
		)
	}

	private fun findLayoutPath(dirPath: String): String? {
		val hd = "$dirPath/resource/HD_BackgroundLayout.txt"
		if (fileManager.fileExistsAtPath(hd)) return hd
		val def = "$dirPath/resource/BackgroundLayout.txt"
		if (fileManager.fileExistsAtPath(def)) return def
		return null
	}

	private fun computeBackgroundSignature(dirPath: String): String? {
		val layoutPath = findLayoutPath(dirPath)
		return if (layoutPath == null) {
			KmpBackgroundBitmap.defaultTilePaths().joinToString("|") { rel ->
				val p = "$dirPath/$rel"
				"$p:${fileManager.fileExistsAtPath(p)}"
			}
		} else {
			val text = readTextFile(layoutPath) ?: return null
			val layout = KmpBackgroundBitmap.parseLayoutText(text)
			(listOf(layoutPath) + layout.tiles.map { "$dirPath/${it.relativePath}" }).joinToString("|") { p ->
				"$p:${fileManager.fileExistsAtPath(p)}"
			}
		}
	}

	private fun createBackground(dirPath: String): ImageBitmap? {
		val layoutPath = findLayoutPath(dirPath)
		val provider: (String) -> ByteArray? = { rel -> readBytes("$dirPath/$rel") }
		return if (layoutPath == null) {
			KmpBackgroundBitmap.composeDefaultGrid(provider)
		} else {
			val text = readTextFile(layoutPath) ?: return null
			val layout = KmpBackgroundBitmap.parseLayoutText(text)
			KmpBackgroundBitmap.composeFromLayout(layout, provider)
		}
	}

	override fun launchGame(game: GameInfo, onUiEvent: (UiEvent) -> Unit) {
		val settings = getGameSettings(game.dirName)
		val args = buildString {
			if (game.dirName != "valve") {
				append("-game ").append(game.dirName).append(' ')
			}
			append(settings.arguments)
		}.trim()

		val launcher = onLaunchEngine
		if (launcher != null) {
			launcher(game.basedirPath, game.dirName, args)
		} else {
			onUiEvent(
				UiEvent.LaunchError(
					title = "Xash3D FWGS",
					message = "Engine binary is not linked into this iOS target. Build with Xash3D iOS framework to launch ${game.title}."
				)
			)
		}
	}

	override fun getGameSettings(gameDirName: String): GameSettingsData {
		return GameSettingsData(
			arguments = defaults.stringForKey("game.$gameDirName.arguments") ?: "-console -log",
			useVolumeButtons = false,
			enableYapbBots = defaults.objectForKey("game.$gameDirName.enable_yapb_bots")?.let {
				defaults.boolForKey("game.$gameDirName.enable_yapb_bots")
			} ?: true,
			separateLibraries = false,
			packageName = getAppPackageName(),
		)
	}

	override fun saveGameArguments(gameDirName: String, args: String) {
		defaults.setObject(args, forKey = "game.$gameDirName.arguments")
		defaults.synchronize()
	}

	override fun saveGameUseVolumeButtons(gameDirName: String, enabled: Boolean) = Unit

	override fun saveGameEnableYapbBots(gameDirName: String, enabled: Boolean) {
		defaults.setBool(enabled, forKey = "game.$gameDirName.enable_yapb_bots")
		defaults.synchronize()
	}

	override fun saveGameSeparateLibraries(gameDirName: String, enabled: Boolean) = Unit

	override fun getAppName(): String = "Xash3D FWGS"
	override fun getAppPackageName(): String = "su.xash.engine"

	override fun openUrl(url: String) {
		val nsUrl = NSURL.URLWithString(url) ?: return
		UIApplication.sharedApplication.openURL(nsUrl, emptyMap<Any?, Any>(), null)
	}

	override fun getCrashLogs(): List<CrashLogEntry> = emptyList()
	override fun deleteCrashLog(entry: CrashLogEntry) = Unit
	override fun sendCrashByEmail(entry: CrashLogEntry) = Unit
	override fun shareCrash(entry: CrashLogEntry) = Unit
	override fun checkForUpdatesManually() = Unit
	override fun onAppStarted() = Unit

	private fun listDirectory(path: String): List<String> {
		val items = fileManager.contentsOfDirectoryAtPath(path, error = null) ?: return emptyList()
		return items.mapNotNull { it as? String }
	}

	private fun isDirectory(path: String): Boolean {
		// Check via contentsOfDirectoryAtPath != null or attributes
		return fileManager.contentsOfDirectoryAtPath(path, error = null) != null
	}

	private fun checkIfGamedir(dirPath: String): String? {
		for (name in listDirectory(dirPath)) {
			if (name.equals("liblist.gam", ignoreCase = true) ||
				name.equals("gameinfo.txt", ignoreCase = true)
			) {
				val full = "$dirPath/$name"
				if (!isDirectory(full)) return full
			}
		}
		return null
	}

	private fun readTextFile(path: String): String? {
		return NSString.stringWithContentsOfFile(path, encoding = NSUTF8StringEncoding, error = null)
	}

	private fun readBytes(path: String): ByteArray? {
		val data = platform.Foundation.NSData.dataWithContentsOfFile(path) ?: return null
		val length = data.length.toInt()
		if (length <= 0) return null
		val bytes = ByteArray(length)
		bytes.usePinned { pinned ->
			memcpy(pinned.addressOf(0), data.bytes, data.length)
		}
		return bytes
	}
}
