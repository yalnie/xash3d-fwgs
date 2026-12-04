package su.xash.engine.util

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

actual fun pixelsToImageBitmap(pixels: IntArray, width: Int, height: Int): ImageBitmap? {
	if (width <= 0 || height <= 0 || pixels.size < width * height) return null
	val bytes = ByteArray(width * height * 4)
	for (i in 0 until width * height) {
		val argb = pixels[i]
		val o = i * 4
		bytes[o] = (argb and 0xFF).toByte()
		bytes[o + 1] = ((argb shr 8) and 0xFF).toByte()
		bytes[o + 2] = ((argb shr 16) and 0xFF).toByte()
		bytes[o + 3] = ((argb shr 24) and 0xFF).toByte()
	}
	val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
	return Image.makeRaster(info, bytes, width * 4).toComposeImageBitmap()
}

actual fun decodeImageBytes(bytes: ByteArray): ImageBitmap? {
	return runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
}
