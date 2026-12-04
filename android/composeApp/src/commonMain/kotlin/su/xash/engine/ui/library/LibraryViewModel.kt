package su.xash.engine.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import su.xash.engine.platform.GameInfo
import su.xash.engine.platform.PlatformBridge
import su.xash.engine.platform.UiEvent

class LibraryViewModel(val platform: PlatformBridge) : ViewModel() {
	private val _installedGames = MutableStateFlow<List<GameInfo>>(emptyList())
	val installedGames: StateFlow<List<GameInfo>> = _installedGames.asStateFlow()

	private val _isReloading = MutableStateFlow(false)
	val isReloading: StateFlow<Boolean> = _isReloading.asStateFlow()

	private val _selectedGame = MutableStateFlow<GameInfo?>(null)
	val selectedGame: StateFlow<GameInfo?> = _selectedGame.asStateFlow()

	private val _uiEvent = MutableStateFlow<UiEvent?>(null)
	val uiEvent: StateFlow<UiEvent?> = _uiEvent.asStateFlow()

	private var scanJob: Job? = null
	private var scanningRootPath: String? = null
	private var scannedRootPath: String? = null

	fun reloadGames() {
		val rootPath = platform.getGamePath()
		if (rootPath != scanningRootPath) {
			startScan(rootPath)
		}
	}

	private fun startScan(rootPath: String) {
		scanJob?.cancel()
		scanningRootPath = rootPath
		_isReloading.value = true

		val previousGames = _installedGames.value

		val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
			val games = try {
				withContext(Dispatchers.IO) {
					platform.scanGames(rootPath, previousGames)
				}
			} catch (e: CancellationException) {
				throw e
			} catch (_: Exception) {
				null
			}

			if (games != null) {
				_installedGames.value = games
			} else if (scannedRootPath != rootPath) {
				_installedGames.value = emptyList()
			}
			scannedRootPath = rootPath
			scanJob = null
			scanningRootPath = null
			_isReloading.value = false
		}

		scanJob = job
		job.start()
	}

	fun setSelectedGame(game: GameInfo) {
		_selectedGame.value = game
	}

	fun launchGame(game: GameInfo) {
		platform.launchGame(game) { event ->
			_uiEvent.value = event
		}
	}

	fun clearUiEvent() {
		_uiEvent.value = null
	}
}
