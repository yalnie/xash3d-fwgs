package su.xash.engine.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

actual fun pixelsToImageBitmap(pixels: IntArray, width: Int, height: Int): ImageBitmap? {
	if (width <= 0 || height <= 0 || pixels.size < width * height) return null
	return Bitmap.createBitmap(pixels, 0, width, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}

actual fun decodeImageBytes(bytes: ByteArray): ImageBitmap? {
	return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}
