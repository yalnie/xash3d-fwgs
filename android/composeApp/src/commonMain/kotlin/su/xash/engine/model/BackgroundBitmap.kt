package su.xash.engine.model

import androidx.compose.ui.graphics.ImageBitmap
import su.xash.engine.util.TgaReader
import su.xash.engine.util.pixelsToImageBitmap

object KmpBackgroundBitmap {
	private const val BACKGROUND_ROWS = 3
	private const val BACKGROUND_COLUMNS = 4
	private const val BACKGROUND_WIDTH = 800
	private const val BACKGROUND_HEIGHT = 600

	data class TileSpec(val relativePath: String, val x: Int, val y: Int)
	data class LayoutSpec(val width: Int, val height: Int, val tiles: List<TileSpec>)

	fun defaultTilePaths(): List<String> = buildList {
		for (i in 0 until BACKGROUND_ROWS) {
			for (j in 0 until BACKGROUND_COLUMNS) {
				add("resource/background/${BACKGROUND_WIDTH}_${i + 1}_${'a' + j}_loading.tga")
			}
		}
	}

	fun parseLayoutText(text: String): LayoutSpec {
		var width = BACKGROUND_WIDTH
		var height = BACKGROUND_HEIGHT
		val tiles = mutableListOf<TileSpec>()

		val tokens = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
		var idx = 0
		while (idx < tokens.size) {
			when (val tok = tokens[idx]) {
				"resolution" -> {
					if (idx + 2 < tokens.size) {
						width = tokens[idx + 1].toIntOrNull() ?: BACKGROUND_WIDTH
						height = tokens[idx + 2].toIntOrNull() ?: BACKGROUND_HEIGHT
						tiles.clear()
					}
					idx += 3
				}
				else -> {
					if (idx + 3 < tokens.size) {
						val x = tokens[idx + 2].toIntOrNull() ?: 0
						val y = tokens[idx + 3].toIntOrNull() ?: 0
						tiles.add(TileSpec(tok, x, y))
					}
					idx += 4
				}
			}
		}
		return LayoutSpec(width, height, tiles)
	}

	fun composeDefaultGrid(tileBytesProvider: (String) -> ByteArray?): ImageBitmap? {
		val outPixels = IntArray(BACKGROUND_WIDTH * BACKGROUND_HEIGHT)
		var y = 0
		for (i in 0 until BACKGROUND_ROWS) {
			var x = 0
			var rowHeight = 0
			for (j in 0 until BACKGROUND_COLUMNS) {
				val relPath = "resource/background/${BACKGROUND_WIDTH}_${i + 1}_${'a' + j}_loading.tga"
				val bytes = tileBytesProvider(relPath) ?: return null
				if (bytes.size < 18) return null
				val tw = TgaReader.getWidth(bytes)
				val th = TgaReader.getHeight(bytes)
				val tp = TgaReader.read(bytes, TgaReader.ARGB)
				blit(tp, tw, th, outPixels, BACKGROUND_WIDTH, BACKGROUND_HEIGHT, x, y)
				x += tw
				rowHeight = th
			}
			y += rowHeight
		}
		return pixelsToImageBitmap(outPixels, BACKGROUND_WIDTH, BACKGROUND_HEIGHT)
	}

	fun composeFromLayout(layout: LayoutSpec, tileBytesProvider: (String) -> ByteArray?): ImageBitmap? {
		if (layout.width <= 0 || layout.height <= 0 || layout.tiles.isEmpty()) return null
		val outPixels = IntArray(layout.width * layout.height)
		for (tile in layout.tiles) {
			val bytes = tileBytesProvider(tile.relativePath) ?: return null
			if (bytes.size < 18) return null
			val tw = TgaReader.getWidth(bytes)
			val th = TgaReader.getHeight(bytes)
			val tp = TgaReader.read(bytes, TgaReader.ARGB)
			blit(tp, tw, th, outPixels, layout.width, layout.height, tile.x, tile.y)
		}
		return pixelsToImageBitmap(outPixels, layout.width, layout.height)
	}

	private fun blit(
		src: IntArray, srcW: Int, srcH: Int,
		dst: IntArray, dstW: Int, dstH: Int,
		dstX: Int, dstY: Int
	) {
		for (sy in 0 until srcH) {
			val dy = dstY + sy
			if (dy < 0 || dy >= dstH) continue
			for (sx in 0 until srcW) {
				val dx = dstX + sx
				if (dx < 0 || dx >= dstW) continue
				dst[dy * dstW + dx] = src[sy * srcW + sx]
			}
		}
	}
}
