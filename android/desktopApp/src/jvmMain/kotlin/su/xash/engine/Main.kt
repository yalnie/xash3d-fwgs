package su.xash.engine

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
	val platform = DesktopPlatformBridge()
	val iconPainter = runCatching {
		val iconFile = File("icons/icon.png").takeIf { it.isFile }
			?: File("desktopApp/icons/icon.png").takeIf { it.isFile }
		iconFile?.readBytes()?.let { decodeImageBytes(it) }?.let { BitmapPainter(it) }
	}.getOrNull()

	Window(
		onCloseRequest = ::exitApplication,
		title = "Xash3D FWGS",
		icon = iconPainter,
		state = rememberWindowState(width = 480.dp, height = 800.dp),
	) {
		XashApp(platform)
	}
}
