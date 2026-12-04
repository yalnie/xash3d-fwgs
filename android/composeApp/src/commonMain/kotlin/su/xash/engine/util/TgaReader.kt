package su.xash.engine.util

import androidx.compose.ui.graphics.ImageBitmap

object TgaReader {
	data class Order(val redShift: Int, val greenShift: Int, val blueShift: Int, val alphaShift: Int)

	val ARGB = Order(16, 8, 0, 24)

	private const val COLORMAP = 1
	private const val RGB = 2
	private const val GRAYSCALE = 3
	private const val COLORMAP_RLE = 9
	private const val RGB_RLE = 10
	private const val GRAYSCALE_RLE = 11

	private const val RIGHT_ORIGIN = 0x10
	private const val UPPER_ORIGIN = 0x20

	fun getWidth(buffer: ByteArray): Int =
		(buffer[12].toInt() and 0xFF) or ((buffer[13].toInt() and 0xFF) shl 8)

	fun getHeight(buffer: ByteArray): Int =
		(buffer[14].toInt() and 0xFF) or ((buffer[15].toInt() and 0xFF) shl 8)

	fun decodeToBitmap(buffer: ByteArray): ImageBitmap? {
		if (buffer.size < 18) return null
		val width = getWidth(buffer)
		val height = getHeight(buffer)
		if (width <= 0 || height <= 0) return null
		val pixels = read(buffer, ARGB)
		return pixelsToImageBitmap(pixels, width, height)
	}

	fun read(buffer: ByteArray, order: Order = ARGB): IntArray {
		val type = buffer[2].toInt() and 0xFF
		val colormapOrigin = (buffer[3].toInt() and 0xFF) or ((buffer[4].toInt() and 0xFF) shl 8)
		val colormapLength = (buffer[5].toInt() and 0xFF) or ((buffer[6].toInt() and 0xFF) shl 8)
		val colormapDepth = buffer[7].toInt() and 0xFF
		val width = getWidth(buffer)
		val height = getHeight(buffer)
		val depth = buffer[16].toInt() and 0xFF
		val descriptor = buffer[17].toInt() and 0xFF

		return when (type) {
			COLORMAP -> {
				val offset = 18 + (colormapDepth / 8) * colormapLength
				createPixelsFromColormap(width, height, colormapDepth, buffer, offset, buffer, colormapOrigin, descriptor, order)
			}
			RGB -> createPixelsFromRGB(width, height, depth, buffer, 18, descriptor, order)
			GRAYSCALE -> createPixelsFromGrayscale(width, height, depth, buffer, 18, descriptor, order)
			COLORMAP_RLE -> {
				val offset = 18 + (colormapDepth / 8) * colormapLength
				val decoded = decodeRLE(width, height, depth, buffer, offset)
				createPixelsFromColormap(width, height, colormapDepth, decoded, 0, buffer, colormapOrigin, descriptor, order)
			}
			RGB_RLE -> {
				val decoded = decodeRLE(width, height, depth, buffer, 18)
				createPixelsFromRGB(width, height, depth, decoded, 0, descriptor, order)
			}
			GRAYSCALE_RLE -> {
				val decoded = decodeRLE(width, height, depth, buffer, 18)
				createPixelsFromGrayscale(width, height, depth, decoded, 0, descriptor, order)
			}
			else -> throw IllegalArgumentException("Unsupported image type: $type")
		}
	}

	private fun decodeRLE(width: Int, height: Int, depth: Int, buffer: ByteArray, startOffset: Int): ByteArray {
		var offset = startOffset
		val elementCount = depth / 8
		val elements = ByteArray(elementCount)
		val decodeBufferLength = elementCount * width * height
		val decodeBuffer = ByteArray(decodeBufferLength)
		var decoded = 0
		while (decoded < decodeBufferLength) {
			val packet = buffer[offset++].toInt() and 0xFF
			if ((packet and 0x80) != 0) {
				for (i in 0 until elementCount) elements[i] = buffer[offset++]
				val count = (packet and 0x7F) + 1
				for (i in 0 until count) {
					for (j in 0 until elementCount) {
						decodeBuffer[decoded++] = elements[j]
					}
				}
			} else {
				val count = (packet + 1) * elementCount
				for (i in 0 until count) {
					decodeBuffer[decoded++] = buffer[offset++]
				}
			}
		}
		return decodeBuffer
	}

	private fun targetIndex(width: Int, height: Int, i: Int, j: Int, descriptor: Int): Int {
		val row = if ((descriptor and UPPER_ORIGIN) != 0) i else (height - i - 1)
		val col = if ((descriptor and RIGHT_ORIGIN) != 0) (width - j - 1) else j
		return width * row + col
	}

	private fun createPixelsFromColormap(
		width: Int, height: Int, depth: Int,
		bytes: ByteArray, offset: Int, palette: ByteArray,
		colormapOrigin: Int, descriptor: Int, order: Order
	): IntArray {
		if (depth != 24 && depth != 32) throw IllegalArgumentException("Unsupported depth: $depth")
		val stride = depth / 8
		val pixels = IntArray(width * height)
		for (i in 0 until height) {
			for (j in 0 until width) {
				val colormapIndex = (bytes[offset + width * i + j].toInt() and 0xFF) - colormapOrigin
				val color = if (colormapIndex >= 0) {
					val idx = stride * colormapIndex + 18
					val b = palette[idx].toInt() and 0xFF
					val g = palette[idx + 1].toInt() and 0xFF
					val r = palette[idx + 2].toInt() and 0xFF
					val a = if (stride == 4) palette[idx + 3].toInt() and 0xFF else 0xFF
					(r shl order.redShift) or (g shl order.greenShift) or (b shl order.blueShift) or (a shl order.alphaShift)
				} else {
					0xFFFFFFFF.toInt()
				}
				pixels[targetIndex(width, height, i, j, descriptor)] = color
			}
		}
		return pixels
	}

	private fun createPixelsFromRGB(
		width: Int, height: Int, depth: Int,
		bytes: ByteArray, offset: Int, descriptor: Int, order: Order
	): IntArray {
		if (depth != 24 && depth != 32) throw IllegalArgumentException("Unsupported depth: $depth")
		val stride = depth / 8
		val pixels = IntArray(width * height)
		for (i in 0 until height) {
			for (j in 0 until width) {
				val idx = offset + stride * (width * i + j)
				val b = bytes[idx].toInt() and 0xFF
				val g = bytes[idx + 1].toInt() and 0xFF
				val r = bytes[idx + 2].toInt() and 0xFF
				val a = if (stride == 4) bytes[idx + 3].toInt() and 0xFF else 0xFF
				pixels[targetIndex(width, height, i, j, descriptor)] =
					(r shl order.redShift) or (g shl order.greenShift) or (b shl order.blueShift) or (a shl order.alphaShift)
			}
		}
		return pixels
	}

	private fun createPixelsFromGrayscale(
		width: Int, height: Int, depth: Int,
		bytes: ByteArray, offset: Int, descriptor: Int, order: Order
	): IntArray {
		if (depth != 8 && depth != 16) throw IllegalArgumentException("Unsupported depth: $depth")
		val stride = depth / 8
		val pixels = IntArray(width * height)
		for (i in 0 until height) {
			for (j in 0 until width) {
				val idx = offset + stride * (width * i + j)
				val e = bytes[idx].toInt() and 0xFF
				val a = if (stride == 2) bytes[idx + 1].toInt() and 0xFF else 0xFF
				pixels[targetIndex(width, height, i, j, descriptor)] =
					(e shl order.redShift) or (e shl order.greenShift) or (e shl order.blueShift) or (a shl order.alphaShift)
			}
		}
		return pixels
	}
}
