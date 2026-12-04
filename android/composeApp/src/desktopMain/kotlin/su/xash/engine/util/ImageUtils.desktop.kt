package su.xash.engine.util

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

private const val MAX_COVER_WIDTH = 800
private const val MAX_COVER_HEIGHT = 600

actual fun pixelsToImageBitmap(pixels: IntArray, width: Int, height: Int): ImageBitmap? {
	if (width <= 0 || height <= 0 || pixels.size < width * height) return null
	// Downscale large HD backgrounds to save RAM on desktop
	val scale = maxOf(
		(width + MAX_COVER_WIDTH - 1) / MAX_COVER_WIDTH,
		(height + MAX_COVER_HEIGHT - 1) / MAX_COVER_HEIGHT,
		1,
	)
	val outW = (width / scale).coerceAtLeast(1)
	val outH = (height / scale).coerceAtLeast(1)
	val bytes = ByteArray(outW * outH * 4)
	for (y in 0 until outH) {
		val srcRow = (y * scale) * width
		val dstRow = y * outW
		for (x in 0 until outW) {
			val argb = pixels[srcRow + x * scale]
			val o = (dstRow + x) * 4
			bytes[o] = (argb and 0xFF).toByte()
			bytes[o + 1] = ((argb shr 8) and 0xFF).toByte()
			bytes[o + 2] = ((argb shr 16) and 0xFF).toByte()
			bytes[o + 3] = ((argb shr 24) and 0xFF).toByte()
		}
	}
	val info = ImageInfo(outW, outH, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
	return Image.makeRaster(info, bytes, outW * 4).toComposeImageBitmap()
}

actual fun decodeImageBytes(bytes: ByteArray): ImageBitmap? {
	return runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
}
