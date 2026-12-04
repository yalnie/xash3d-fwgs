package su.xash.engine.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Exact colors from colors.xml & themes.xml
val ValveRed = Color(0xFFF74843)
val HlOrange = Color(0xFFFB7E14)
val Black = Color(0xFF000000)
val HlDarkGrey = Color(0xFF151515)
val HlGrey = Color(0xFF292929)

private val XashColorScheme = darkColorScheme(
	primary = HlOrange,
	onPrimary = HlDarkGrey,
	secondary = HlOrange,
	onSecondary = HlDarkGrey,
	background = HlDarkGrey,
	onBackground = Color.White,
	surface = HlGrey,
	onSurface = Color.White,
	surfaceVariant = HlGrey,
	onSurfaceVariant = Color(0xFFCAC4D0),
	surfaceContainerLowest = HlDarkGrey,
	surfaceContainerLow = HlGrey,
	surfaceContainer = HlGrey,
	surfaceContainerHigh = HlGrey,
	surfaceContainerHighest = HlGrey,
	error = ValveRed,
	onError = Color.White,
)

@Composable
fun XashTheme(content: @Composable () -> Unit) {
	MaterialTheme(
		colorScheme = XashColorScheme,
		content = content
	)
}
