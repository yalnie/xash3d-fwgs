package su.xash.engine.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.prefs.Preferences
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

class DesktopGameLibDownloader {
	private val prefs: Preferences =
		Preferences.userRoot().node("su/xash/engine/gamelib_metadata")

	data class ManifestEntry(
		val modKey: String,
		val platformArch: String,
		val filename: String,
		val sha256: String,
		val sourceUrl: String?,
		val sourceBranch: String?,
		val sourceCommit: String?,
	)

	data class SourceInfo(
		val url: String?,
		val branch: String?,
		val commit: String?,
	)

	sealed class Lookup {
		data class Available(val entry: ManifestEntry) : Lookup()
		data object NotInManifest : Lookup()
		data class Error(val cause: Throwable) : Lookup()
	}

	/**
	 * Maps host OS + CPU architecture to library-suffix / hlsdk-mega-build platform-arch keys.
	 * Windows i386 is intentionally unsupported (returns empty list).
	 */
	fun getPlatformArchCandidates(): List<String> {
		val os = System.getProperty("os.name").orEmpty().lowercase()
		val rawArch = System.getProperty("os.arch").orEmpty().lowercase()
		val arch = when {
			rawArch in setOf("amd64", "x86_64", "x64") -> "amd64"
			rawArch in setOf("aarch64", "arm64") -> "arm64"
			rawArch in setOf("x86", "i386", "i486", "i586", "i686") -> "i386"
			rawArch.startsWith("arm") -> "armv7l"
			else -> return emptyList()
		}
		return when {
			os.contains("win") -> {
				if (arch == "i386") emptyList() else listOf("win32-$arch")
			}
			os.contains("mac") || os.contains("darwin") -> {
				listOf("darwin-$arch", "macos-$arch", "osx-$arch")
			}
			os.contains("linux") -> listOf("linux-$arch")
			else -> emptyList()
		}
	}

	fun isSupportedPlatform(): Boolean = getPlatformArchCandidates().isNotEmpty()

	fun isDownloaded(gameDir: File): Boolean {
		if (prefs.get("${gameDir.name}_sha256", null) != null) return true
		val dlls = File(gameDir, "dlls").list()?.isNotEmpty() == true
		val clDlls = File(gameDir, "cl_dlls").list()?.isNotEmpty() == true
		return dlls && clDlls
	}

	fun getSourceInfo(gamedir: String): SourceInfo? {
		val url = prefs.get("${gamedir}_source_url", null)?.ifEmpty { null }
		val branch = prefs.get("${gamedir}_source_branch", null)?.ifEmpty { null }
		val commit = prefs.get("${gamedir}_source_commit", null)?.ifEmpty { null }
		if (url == null && branch == null && commit == null) return null
		return SourceInfo(url, branch, commit)
	}

	fun getDownloadTime(gamedir: String): Long =
		prefs.getLong("${gamedir}_download_time", 0L)

	private fun cacheFile(): File {
		val dir = File(System.getProperty("user.home"), ".xash3d-fwgs/cache").apply { mkdirs() }
		return File(dir, "hlsdk-manifest.json")
	}

	@Suppress("UNCHECKED_CAST")
	private fun fetchManifestOrError(): Pair<Map<String, Any?>?, Throwable?> {
		val cache = cacheFile()
		var conn: HttpURLConnection? = null
		try {
			conn = URL(MANIFEST_URL).openConnection() as HttpURLConnection
			conn.connectTimeout = 10000
			conn.readTimeout = 15000
			conn.instanceFollowRedirects = true
			conn.connect()

			if (conn.responseCode != HttpURLConnection.HTTP_OK) {
				val err = IOException("HTTP ${conn.responseCode} fetching manifest")
				val cached = readCachedManifest(cache)
				return if (cached != null) cached to null else null to err
			}

			val text = conn.inputStream.bufferedReader().use { it.readText() }
			val root = MiniJson.parseObject(text)
				?: return null to IOException("Invalid manifest JSON")
			val version = (root["version"] as? Number)?.toInt()
			if (version != MANIFEST_VERSION) {
				return null to IOException("Unsupported manifest version: $version")
			}
			cache.writeText(text)
			return root to null
		} catch (e: Exception) {
			val cached = readCachedManifest(cache)
			return if (cached != null) cached to null else null to e
		} finally {
			conn?.disconnect()
		}
	}

	private fun readCachedManifest(cache: File): Map<String, Any?>? {
		if (!cache.isFile) return null
		val root = runCatching { MiniJson.parseObject(cache.readText()) }.getOrNull() ?: return null
		val version = (root["version"] as? Number)?.toInt()
		return if (version == MANIFEST_VERSION) root else null
	}

	@Suppress("UNCHECKED_CAST")
	private fun lookupEntry(manifest: Map<String, Any?>, gamedir: String): ManifestEntry? {
		val candidates = getPlatformArchCandidates()
		if (candidates.isEmpty()) return null
		val mods = manifest["mods"] as? Map<String, Any?> ?: return null

		val modKey = mods.keys.firstOrNull { it.equals(gamedir, ignoreCase = true) } ?: return null
		val modObj = mods[modKey] as? Map<String, Any?> ?: return null
		val builds = modObj["builds"] as? Map<String, Any?> ?: return null

		for (platformArch in candidates) {
			val build = builds[platformArch] as? Map<String, Any?> ?: continue
			val filename = build["filename"] as? String ?: ""
			val sha256 = build["sha256"] as? String ?: ""
			if (filename.isEmpty() || sha256.isEmpty()) continue
			val source = build["source"] as? Map<String, Any?>
			return ManifestEntry(
				modKey = modKey,
				platformArch = platformArch,
				filename = filename,
				sha256 = sha256.lowercase(),
				sourceUrl = (source?.get("url") as? String)?.ifEmpty { null },
				sourceBranch = (source?.get("branch") as? String)?.ifEmpty { null },
				sourceCommit = (source?.get("commit") as? String)?.ifEmpty { null },
			)
		}
		return null
	}

	suspend fun lookupBuild(gamedir: String): Lookup = withContext(Dispatchers.IO) {
		if (!isSupportedPlatform()) return@withContext Lookup.NotInManifest
		val (manifest, error) = fetchManifestOrError()
		if (manifest == null) {
			return@withContext Lookup.Error(error ?: IOException("Failed to fetch manifest"))
		}
		val entry = lookupEntry(manifest, gamedir) ?: return@withContext Lookup.NotInManifest
		Lookup.Available(entry)
	}

	suspend fun download(
		gamedir: String,
		baseDir: File,
		onProgress: (Long, Long) -> Unit,
	): Result<Unit> = withContext(Dispatchers.IO) {
		val (manifest, error) = fetchManifestOrError()
		if (manifest == null) {
			return@withContext Result.failure(error ?: IOException("Failed to fetch manifest"))
		}
		val entry = lookupEntry(manifest, gamedir)
			?: return@withContext Result.failure(IOException("No build for '$gamedir' on this platform"))

		val url = "$RELEASE_BASE_URL/${entry.filename}"
		val tempDir = File(System.getProperty("user.home"), ".xash3d-fwgs/cache").apply { mkdirs() }
		val tempFile = File(tempDir, entry.filename)

		try {
			coroutineContext.ensureActive()
			downloadFile(url, tempFile, onProgress)

			val actualSha = computeSha256(tempFile)
			if (!actualSha.equals(entry.sha256, ignoreCase = true)) {
				return@withContext Result.failure(IOException("SHA-256 mismatch: expected ${entry.sha256}, got $actualSha"))
			}

			baseDir.mkdirs()
			val baseCanon = baseDir.canonicalPath
			ZipInputStream(tempFile.inputStream()).use { zip ->
				var ze = zip.nextEntry
				while (ze != null) {
					coroutineContext.ensureActive()
					if (!ze.isDirectory) {
						val outFile = File(baseDir, ze.name)
						if (!outFile.canonicalPath.startsWith(baseCanon + File.separator)) {
							throw SecurityException("Zip path traversal: ${ze.name}")
						}
						outFile.parentFile?.mkdirs()
						FileOutputStream(outFile).use { zip.copyTo(it) }
						if (outFile.name.endsWith(".so") || outFile.name.endsWith(".dylib")) {
							outFile.setExecutable(true, false)
						}
					}
					zip.closeEntry()
					ze = zip.nextEntry
				}
			}

			prefs.put("${gamedir}_sha256", entry.sha256)
			prefs.put("${gamedir}_filename", entry.filename)
			prefs.put("${gamedir}_source_url", entry.sourceUrl ?: "")
			prefs.put("${gamedir}_source_branch", entry.sourceBranch ?: "")
			prefs.put("${gamedir}_source_commit", entry.sourceCommit ?: "")
			prefs.putLong("${gamedir}_download_time", System.currentTimeMillis())
			prefs.flush()

			Result.success(Unit)
		} catch (e: Exception) {
			Result.failure(e)
		} finally {
			tempFile.delete()
		}
	}

	private suspend fun downloadFile(url: String, dest: File, onProgress: (Long, Long) -> Unit) {
		var conn: HttpURLConnection? = null
		try {
			conn = URL(url).openConnection() as HttpURLConnection
			conn.connectTimeout = 10000
			conn.readTimeout = 30000
			conn.instanceFollowRedirects = true
			conn.connect()

			if (conn.responseCode !in 200..299) {
				throw IOException("HTTP ${conn.responseCode}: $url")
			}

			val total = conn.contentLengthLong
			var downloaded = 0L
			var lastEmit = 0L
			conn.inputStream.use { input ->
				FileOutputStream(dest).use { output ->
					val buf = ByteArray(65536)
					while (true) {
						coroutineContext.ensureActive()
						val read = input.read(buf)
						if (read < 0) break
						output.write(buf, 0, read)
						downloaded += read
						val now = System.currentTimeMillis()
						if (now - lastEmit >= 100L) {
							lastEmit = now
							withContext(Dispatchers.Main) { onProgress(downloaded, total) }
						}
					}
				}
			}
			withContext(Dispatchers.Main) { onProgress(downloaded, total) }
		} finally {
			conn?.disconnect()
		}
	}

	private fun computeSha256(file: File): String {
		val digest = MessageDigest.getInstance("SHA-256")
		file.inputStream().use { input ->
			val buf = ByteArray(65536)
			while (true) {
				val read = input.read(buf)
				if (read < 0) break
				digest.update(buf, 0, read)
			}
		}
		return digest.digest().joinToString("") { "%02x".format(it) }
	}

	companion object {
		private const val RELEASE_BASE_URL =
			"https://github.com/FWGS/hlsdk-mega-build/releases/download/continuous"
		private const val MANIFEST_URL = "$RELEASE_BASE_URL/manifest.json"
		private const val MANIFEST_VERSION = 1
	}
}

private object MiniJson {
	fun parseObject(text: String): Map<String, Any?>? {
		val p = Parser(text)
		return p.parseValue() as? Map<String, Any?>
	}

	private class Parser(private val s: String) {
		private var pos = 0

		fun parseValue(): Any? {
			skipWs()
			if (pos >= s.length) return null
			return when (val c = s[pos]) {
				'{' -> parseObj()
				'[' -> parseArr()
				'"' -> parseStr()
				't' -> { pos += 4; true }
				'f' -> { pos += 5; false }
				'n' -> { pos += 4; null }
				'-', in '0'..'9' -> parseNum()
				else -> throw IllegalArgumentException("Unexpected '$c' at $pos")
			}
		}

		private fun parseObj(): Map<String, Any?> {
			pos++ // '{'
			val map = LinkedHashMap<String, Any?>()
			skipWs()
			if (pos < s.length && s[pos] == '}') { pos++; return map }
			while (pos < s.length) {
				skipWs()
				val key = parseStr()
				skipWs()
				if (pos < s.length && s[pos] == ':') pos++
				map[key] = parseValue()
				skipWs()
				if (pos < s.length && s[pos] == ',') { pos++; continue }
				if (pos < s.length && s[pos] == '}') { pos++; break }
				break
			}
			return map
		}

		private fun parseArr(): List<Any?> {
			pos++ // '['
			val list = ArrayList<Any?>()
			skipWs()
			if (pos < s.length && s[pos] == ']') { pos++; return list }
			while (pos < s.length) {
				list.add(parseValue())
				skipWs()
				if (pos < s.length && s[pos] == ',') { pos++; continue }
				if (pos < s.length && s[pos] == ']') { pos++; break }
				break
			}
			return list
		}

		private fun parseStr(): String {
			pos++ // '"'
			val sb = StringBuilder()
			while (pos < s.length) {
				val c = s[pos++]
				if (c == '"') return sb.toString()
				if (c == '\\' && pos < s.length) {
					when (val esc = s[pos++]) {
						'"', '\\', '/' -> sb.append(esc)
						'b' -> sb.append('\b')
						'f' -> sb.append('\u000C')
						'n' -> sb.append('\n')
						'r' -> sb.append('\r')
						't' -> sb.append('\t')
						'u' -> {
							val hex = s.substring(pos, (pos + 4).coerceAtMost(s.length))
							sb.append(hex.toInt(16).toChar())
							pos += 4
						}
						else -> sb.append(esc)
					}
				} else {
					sb.append(c)
				}
			}
			return sb.toString()
		}

		private fun parseNum(): Number {
			val start = pos
			while (pos < s.length && s[pos] in "-0123456789.eE+") pos++
			val raw = s.substring(start, pos)
			return if (raw.contains('.') || raw.contains('e') || raw.contains('E')) {
				raw.toDouble()
			} else {
				raw.toLong()
			}
		}

		private fun skipWs() {
			while (pos < s.length && s[pos].isWhitespace()) pos++
		}
	}
}
