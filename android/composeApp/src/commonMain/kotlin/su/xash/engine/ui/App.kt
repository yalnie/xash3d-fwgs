package su.xash.engine.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import su.xash.engine.platform.PlatformBridge
import su.xash.engine.shared.resources.Res
import su.xash.engine.shared.resources.app_settings
import su.xash.engine.shared.resources.crash_logs
import su.xash.engine.shared.resources.game_settings
import su.xash.engine.shared.resources.ic_baseline_settings_24
import su.xash.engine.shared.resources.library
import su.xash.engine.ui.library.LibraryViewModel
import su.xash.engine.ui.screens.AppSettingsScreen
import su.xash.engine.ui.screens.CrashLogsScreen
import su.xash.engine.ui.screens.GameSettingsScreen
import su.xash.engine.ui.screens.LibraryScreen
import su.xash.engine.ui.theme.HlDarkGrey
import su.xash.engine.ui.theme.HlOrange
import su.xash.engine.ui.theme.XashTheme

enum class XashRoute {
	Library,
	GameSettings,
	AppSettings,
	CrashLogs,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XashApp(platform: PlatformBridge) {
	XashTheme {
		val navController = rememberNavController()
		val viewModel: LibraryViewModel = viewModel { LibraryViewModel(platform) }
		val backStackEntry by navController.currentBackStackEntryAsState()
		val currentRoute = when (backStackEntry?.destination?.route) {
			XashRoute.GameSettings.name -> XashRoute.GameSettings
			XashRoute.AppSettings.name -> XashRoute.AppSettings
			XashRoute.CrashLogs.name -> XashRoute.CrashLogs
			else -> XashRoute.Library
		}

		LaunchedEffect(Unit) {
			platform.onAppStarted()
		}

		val title = when (currentRoute) {
			XashRoute.Library -> stringResource(Res.string.library)
			XashRoute.GameSettings -> stringResource(Res.string.game_settings)
			XashRoute.AppSettings -> stringResource(Res.string.app_settings)
			XashRoute.CrashLogs -> stringResource(Res.string.crash_logs)
		}

		Scaffold(
			containerColor = HlDarkGrey,
			topBar = {
				TopAppBar(
					title = { Text(title, color = Color.White) },
					colors = TopAppBarDefaults.topAppBarColors(
						containerColor = HlDarkGrey,
						titleContentColor = Color.White,
						navigationIconContentColor = HlOrange,
						actionIconContentColor = HlOrange,
					),
					navigationIcon = {
						if (currentRoute != XashRoute.Library) {
							IconButton(onClick = { navController.navigateUp() }) {
								Icon(
									imageVector = Icons.AutoMirrored.Filled.ArrowBack,
									contentDescription = null,
									tint = HlOrange,
								)
							}
						}
					},
					actions = {
						if (currentRoute == XashRoute.Library) {
							IconButton(onClick = { navController.navigate(XashRoute.AppSettings.name) }) {
								Icon(
									painter = painterResource(Res.drawable.ic_baseline_settings_24),
									contentDescription = stringResource(Res.string.app_settings),
									tint = HlOrange,
								)
							}
						}
					},
				)
			},
		) { innerPadding ->
			NavHost(
				navController = navController,
				startDestination = XashRoute.Library.name,
				modifier = Modifier
					.fillMaxSize()
					.padding(innerPadding),
			) {
				composable(XashRoute.Library.name) {
					LibraryScreen(
						viewModel = viewModel,
						onOpenGameSettings = { navController.navigate(XashRoute.GameSettings.name) },
					)
				}
				composable(XashRoute.GameSettings.name) {
					GameSettingsScreen(viewModel = viewModel)
				}
				composable(XashRoute.AppSettings.name) {
					AppSettingsScreen(
						viewModel = viewModel,
						onOpenCrashLogs = { navController.navigate(XashRoute.CrashLogs.name) },
					)
				}
				composable(XashRoute.CrashLogs.name) {
					CrashLogsScreen(platform = platform)
				}
			}
		}
	}
}
