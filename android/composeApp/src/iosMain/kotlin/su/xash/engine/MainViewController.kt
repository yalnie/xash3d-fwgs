package su.xash.engine

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController
import su.xash.engine.platform.IosPlatformBridge
import su.xash.engine.ui.XashApp

fun MainViewController(): UIViewController = ComposeUIViewController {
	XashApp(IosPlatformBridge())
}
