package su.xash.engine

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import su.xash.engine.model.Game
import su.xash.engine.model.GameLibDownloader
import su.xash.engine.platform.CrashLogEntry
import su.xash.engine.platform.GameInfo
import su.xash.engine.platform.GameSettingsData
import su.xash.engine.platform.PickDirOutcome
import su.xash.engine.platform.PlatformBridge
import su.xash.engine.platform.UiEvent
import su.xash.engine.util.CrashReports
import su.xash.engine.util.GameDataDirectory
import su.xash.engine.util.Nomedia
import su.xash.engine.util.Prefs
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AndroidPlatformBridge(
	private val activity: MainActivity,
	private val openDocumentTreeLauncher: ActivityResultLauncher<Uri?>,
	private val requestPermissionLauncher: ActivityResultLauncher<Array<String>>,
	private val onCheckUpdatesManually: () -> Unit,
	private val onAppStartedCallback: () -> Unit,
) : PlatformBridge {

	private val loadedGames = mutableMapOf<String, Game>()
	private var pendingPickCallback: ((PickDirOutcome) -> Unit)? = null

	override val isAndroid: Boolean = true
	override val isCrashLogsSupported: Boolean = true
	override val isAutoUpdateEnabled: Boolean = BuildConfig.ENABLE_AUTO_UPDATE
	override val defaultGamePath: String
		get() = Prefs.defaultGamePath.absolutePath

	private val appPrefs
		get() = activity.getSharedPreferences(Prefs.APP_PREFERENCES, Context.MODE_PRIVATE)

	override fun getGamePath(): String = Prefs.getGamePath(activity).absolutePath

	override fun setGamePath(path: String?) {
		appPrefs.edit().apply {
			if (path == null) remove(Prefs.GAME_PATH) else putString(Prefs.GAME_PATH, path)
		}.apply()
	}

	override fun isDefaultGamePath(path: String): Boolean = Prefs.isDefaultGamePath(File(path))

	override fun getUseIcons(): Boolean = appPrefs.getBoolean("use_icons", false)

	override fun setUseIcons(value: Boolean) {
		appPrefs.edit().putBoolean("use_icons", value).apply()
	}

	override fun checkPermissions(): Boolean {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
			return Environment.isExternalStorageManager()
		} else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
			return REQUIRED_PERMISSIONS.all {
				ContextCompat.checkSelfPermission(activity, it) == PackageManager.PERMISSION_GRANTED
			}
		}
		return true
	}

	override fun ensurePermissionsOrPrompt(onGranted: () -> Unit) {
		if (checkPermissions()) {
			onGranted()
			return
		}
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
			MaterialAlertDialogBuilder(activity).apply {
				setTitle(R.string.file_access_required)
				setMessage(R.string.file_access_message)
				setPositiveButton(R.string.open_settings) { _, _ ->
					activity.startActivity(
						Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).setData(
							Uri.fromParts("package", BuildConfig.APPLICATION_ID, null)
						)
					)
				}
				setNeutralButton(R.string.done_check_permissions) { _, _ ->
					if (checkPermissions()) onGranted() else ensurePermissionsOrPrompt(onGranted)
				}
				setCancelable(false)
				show()
			}
		} else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
			val permissionsNeeded = REQUIRED_PERMISSIONS.filter {
				ContextCompat.checkSelfPermission(activity, it) != PackageManager.PERMISSION_GRANTED
			}.toTypedArray()
			val showRationale = permissionsNeeded.any {
				ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
			}
			MaterialAlertDialogBuilder(activity).apply {
				setTitle(R.string.external_storage_required)
				setMessage(R.string.external_storage_message)
				setPositiveButton(R.string.open_settings) { _, _ ->
					if (showRationale) {
						requestPermissionLauncher.launch(permissionsNeeded)
					} else {
						activity.startActivity(
							Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
								data = Uri.fromParts("package", activity.packageName, null)
							}
						)
					}
				}
				setNeutralButton(R.string.done_check_permissions) { _, _ ->
					if (checkPermissions()) onGranted() else ensurePermissionsOrPrompt(onGranted)
				}
				setCancelable(false)
				show()
			}
		}
	}

	override fun pickGameDirectory(onOutcome: (PickDirOutcome) -> Unit) {
		pendingPickCallback = onOutcome
		try {
			openDocumentTreeLauncher.launch(null)
		} catch (_: ActivityNotFoundException) {
			pendingPickCallback = null
			onOutcome(PickDirOutcome.Error(activity.getString(R.string.game_data_location_picker_unavailable)))
		}
	}

	fun handlePickedTreeUri(uri: Uri?) {
		val callback = pendingPickCallback ?: return
		pendingPickCallback = null
		if (uri == null) {
			callback(PickDirOutcome.Cancelled)
			return
		}
		when (val result = GameDataDirectory.resolve(activity, uri)) {
			is GameDataDirectory.Result.Failure -> {
				val msg = if (result.formatArgs.isEmpty()) {
					activity.getString(result.messageRes)
				} else {
					activity.getString(result.messageRes, *result.formatArgs.toTypedArray())
				}
				callback(PickDirOutcome.Error(msg))
			}
			is GameDataDirectory.Result.Success -> {
				val dir = result.directory
				if (Game.checkIfGamedir(dir) != null) {
					callback(PickDirOutcome.Error(activity.getString(R.string.game_data_location_select_parent)))
					return
				}
				val hasGames = try {
					dir.listFiles()?.any { it.isDirectory && Game.checkIfGamedir(it) != null }
				} catch (_: SecurityException) {
					null
				}
				if (hasGames == null) {
					callback(PickDirOutcome.Error(activity.getString(R.string.game_data_location_unreadable)))
				} else {
					callback(PickDirOutcome.Success(dir.absolutePath, hasGames))
				}
			}
		}
	}

	override suspend fun scanGames(rootPath: String, previous: List<GameInfo>): List<GameInfo> {
		val root = File(rootPath)
		if (!Nomedia.ensureNomedia(root)) {
			Log.w(TAG, "Cannot create .nomedia in $rootPath")
		}
		val prevAndroidGames = previous.mapNotNull { loadedGames[it.basedirPath] }
		val scanned = Game.getGames(activity.applicationContext, root, prevAndroidGames)
		currentCoroutineContext().ensureActive()

		val result = mutableListOf<GameInfo>()
		for (g in scanned) {
			loadedGames[g.basedir.absolutePath] = g
			result.add(
				GameInfo(
					basedirPath = g.basedir.absolutePath,
					dirName = g.basedir.name,
					title = g.title,
					iconSignature = g.iconSignature,
					coverSignature = g.coverSignature,
					icon = g.icon?.asImageBitmap(),
					cover = g.cover?.asImageBitmap(),
				)
			)
		}
		return result
	}

	override fun launchGame(game: GameInfo, onUiEvent: (UiEvent) -> Unit) {
		val androidGame = loadedGames[game.basedirPath]
		if (androidGame != null) {
			androidGame.startEngine(activity)
		} else {
			val dir = File(game.basedirPath)
			val infoFile = Game.checkIfGamedir(dir) ?: return
			Game(activity, dir, infoFile).startEngine(activity)
		}
	}

	private fun gamePrefs(gameDirName: String) =
		activity.getSharedPreferences(gameDirName, Context.MODE_PRIVATE)

	override fun getGameSettings(gameDirName: String): GameSettingsData {
		val p = gamePrefs(gameDirName)
		val downloader = GameLibDownloader(activity)
		val source = downloader.getSourceInfo(gameDirName)
		val downloadedAt = downloader.getDownloadTime(gameDirName).takeIf { it > 0L }
		return GameSettingsData(
			arguments = p.getString("arguments", "-console -log") ?: "-console -log",
			useVolumeButtons = p.getBoolean("use_volume_buttons", false),
			enableYapbBots = p.getBoolean("enable_yapb_bots", true),
			separateLibraries = p.getBoolean("separate_libraries", false),
			packageName = p.getString("package_name", activity.packageName) ?: activity.packageName,
			sourceUrl = source?.url,
			sourceBranch = source?.branch,
			sourceCommit = source?.commit,
			downloadedAtMs = downloadedAt,
		)
	}

	override fun saveGameArguments(gameDirName: String, args: String) {
		gamePrefs(gameDirName).edit().putString("arguments", args).apply()
	}

	override fun saveGameUseVolumeButtons(gameDirName: String, enabled: Boolean) {
		gamePrefs(gameDirName).edit().putBoolean("use_volume_buttons", enabled).apply()
	}

	override fun saveGameEnableYapbBots(gameDirName: String, enabled: Boolean) {
		gamePrefs(gameDirName).edit().putBoolean("enable_yapb_bots", enabled).apply()
	}

	override fun saveGameSeparateLibraries(gameDirName: String, enabled: Boolean) {
		gamePrefs(gameDirName).edit().putBoolean("separate_libraries", enabled).apply()
	}

	override fun getAppName(): String = activity.getString(R.string.app_name)
	override fun getAppPackageName(): String = activity.packageName

	override fun openUrl(url: String) {
		runCatching {
			activity.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
		}
	}

	override fun getCrashLogs(): List<CrashLogEntry> {
		val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
		return CrashReports.historyDir(activity).listFiles()
			?.filter { it.isDirectory }
			?.sortedByDescending { it.lastModified() }
			?.map { dir ->
				val entry = CrashReports.Entry(dir)
				CrashLogEntry(
					id = dir.absolutePath,
					dirName = dir.name,
					formattedDate = fmt.format(Date(dir.lastModified())),
					summary = entry.summary(),
				)
			}
			?: emptyList()
	}

	override fun deleteCrashLog(entry: CrashLogEntry) {
		File(entry.id).deleteRecursively()
	}

	override fun sendCrashByEmail(entry: CrashLogEntry) {
		CrashReports.sendByEmail(activity, CrashReports.Entry(File(entry.id)))
	}

	override fun shareCrash(entry: CrashLogEntry) {
		CrashReports.share(activity, CrashReports.Entry(File(entry.id)))
	}

	override fun checkForUpdatesManually() = onCheckUpdatesManually()
	override fun onAppStarted() = onAppStartedCallback()

	companion object {
		private const val TAG = "AndroidPlatformBridge"
		private val REQUIRED_PERMISSIONS = arrayOf(
			Manifest.permission.READ_EXTERNAL_STORAGE,
			Manifest.permission.WRITE_EXTERNAL_STORAGE,
		)
	}
}
