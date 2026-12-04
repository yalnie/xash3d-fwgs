package su.xash.engine.util

import androidx.compose.ui.graphics.ImageBitmap

expect fun pixelsToImageBitmap(pixels: IntArray, width: Int, height: Int): ImageBitmap?

expect fun decodeImageBytes(bytes: ByteArray): ImageBitmap?
