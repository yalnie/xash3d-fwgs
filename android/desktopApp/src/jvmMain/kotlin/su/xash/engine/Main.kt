package su.xash.engine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import su.xash.engine.platform.DesktopPlatformBridge
import su.xash.engine.ui.XashApp
import su.xash.engine.util.decodeImageBytes
import java.io.File

fun main() = application {
	var isLauncherVisible by remember { mutableStateOf(true) }
	val platform = remember {
		DesktopPlatformBridge(
			onWindowVisibleChange = { visible -> isLauncherVisible = visible }
		)
	}
	val iconPainter = remember {
		runCatching {
			val iconFile = File("icons/icon.png").takeIf { it.isFile }
				?: File("desktopApp/icons/icon.png").takeIf { it.isFile }
			iconFile?.readBytes()?.let { decodeImageBytes(it) }?.let { BitmapPainter(it) }
		}.getOrNull()
	}

	Window(
		onCloseRequest = ::exitApplication,
		visible = isLauncherVisible,
		title = "Xash3D FWGS",
		icon = iconPainter,
		state = rememberWindowState(width = 480.dp, height = 800.dp),
	) {
		XashApp(platform)
	}
}
