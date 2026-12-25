package com.readingtogether.reader.updates

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

internal object ReleaseUrls {
    const val LATEST = "https://api.github.com/repos/FifteenYouth/reading-together/releases/latest"
    private const val BASE = "https://github.com/FifteenYouth/reading-together/releases/download/"
    private val downloadHosts = setOf("release-assets.githubusercontent.com", "objects.githubusercontent.com", "github-releases.githubusercontent.com")

    fun asset(tag: String, name: String): URI {
        rejectUnless(tag.startsWith("v") && STABLE_VERSION.matches(tag.drop(1)) && name in setOf(APK_ASSET, MANIFEST_ASSET), "无效的发布文件路径")
        return URI("$BASE$tag/$name")
    }

    private fun secure(uri: URI) {
        rejectUnless(uri.scheme.equals("https", true) && uri.host != null && uri.rawUserInfo == null &&
            uri.rawFragment == null && (uri.port == -1 || uri.port == 443), "拒绝不安全的更新下载地址")
    }

    fun validateStart(uri: URI, original: URI) {
        secure(uri)
        val exactAsset = Regex("https://github\\.com/FifteenYouth/reading-together/releases/download/(v[0-9.]+)/(Vreso-preview\\.apk|Vreso-preview\\.json)")
        val match = exactAsset.matchEntire(uri.toString())
        val valid = match != null && STABLE_VERSION.matches(match.groupValues[1].drop(1))
        rejectUnless(uri == original && (uri.toString() == LATEST || valid), "拒绝非指定 GitHub 发布地址")
    }

    fun redirect(from: URI, location: String?, original: URI): URI {
        rejectUnless(!location.isNullOrBlank() && location.length <= 8192, "更新下载重定向无效")
        val next = try { from.resolve(URI(location!!)) } catch (_: Exception) { throw UpdateRejected("更新下载重定向无效") }
        secure(next)
        // API release metadata does not follow redirects to a renamed or unrelated repository.
        rejectUnless(original.toString() != LATEST, "GitHub 发布接口重定向不受支持")
        val host = next.host.lowercase(Locale.ROOT)
        rejectUnless(host in downloadHosts || next == original, "拒绝未经允许的更新下载主机")
        rejectUnless(host !in downloadHosts || !next.rawPath.isNullOrBlank(), "更新下载路径无效")
        return next
    }
}

/** Injectable response seam for tests. Production always uses a normal TLS-verified connection. */
internal interface ReleaseHttp {
    suspend fun get(uri: URI, accept: String, consume: suspend (InputStream, Long?) -> Unit)
}

internal class GithubHttps : ReleaseHttp {
    override suspend fun get(uri: URI, accept: String, consume: suspend (InputStream, Long?) -> Unit) {
        ReleaseUrls.validateStart(uri, uri)
        var next = uri
        repeat(6) { hop ->
            currentCoroutineContext().ensureActive()
            val connection = next.toURL().openConnection() as HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.requestMethod = "GET"
                connection.connectTimeout = 12_000
                connection.readTimeout = 18_000
                connection.useCaches = false
                connection.setRequestProperty("Accept", accept)
                connection.setRequestProperty("Accept-Encoding", "identity")
                connection.setRequestProperty("User-Agent", "Vreso-Preview-Update")
                // Do not read auth/account data or forward bearer tokens/cookies to GitHub/CDN.
                connection.setRequestProperty("Cookie", "")
                if (next.toString() == ReleaseUrls.LATEST) connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                when (val status = connection.responseCode) {
                    301, 302, 303, 307, 308 -> {
                        rejectUnless(hop < 5, "更新下载重定向次数过多")
                        next = ReleaseUrls.redirect(next, connection.getHeaderField("Location"), uri)
                    }
                    200 -> {
                        val contentLength = connection.getHeaderField("Content-Length")?.toLongOrNull()
                        connection.inputStream.use { consume(it, contentLength) }
                        return
                    }
                    403, 429 -> throw UpdateRejected("GitHub 请求暂时受限，请稍后重试")
                    404 -> throw UpdateRejected("暂未找到指定的 GitHub 正式预览发布")
                    else -> throw UpdateRejected("更新服务器返回 HTTP $status")
                }
            } finally { connection.disconnect() }
        }
        throw UpdateRejected("更新下载重定向次数过多")
    }
}

internal data class ReleaseAsset(val name: String, val size: Long, val digest: String?, val uri: URI)

internal class GithubPreviewRelease(private val http: ReleaseHttp = GithubHttps()) {
    suspend fun latest(): PreviewRelease {
        val response = JSONObject(readBytes(URI(ReleaseUrls.LATEST), "application/vnd.github+json", 512L * 1024).decodeToString())
        rejectUnless(!response.optBoolean("draft", true) && !response.optBoolean("prerelease", true), "仅接受正式 GitHub 发布")
        val tag = response.getString("tag_name")
        val apk = getAsset(response, tag, APK_ASSET, MAX_APK_BYTES)
        val manifest = getAsset(response, tag, MANIFEST_ASSET, MAX_MANIFEST_BYTES)
        val bytes = readBytes(manifest.uri, "application/octet-stream", MAX_MANIFEST_BYTES, manifest.size)
        manifest.digest?.let { rejectUnless(digest(bytes) == it, "更新清单与 GitHub 发布校验值不一致") }
        val release = PreviewRelease.fromJson(JSONObject(bytes.decodeToString()), tag)
        rejectUnless(release.size == apk.size && (apk.digest == null || release.sha256 == apk.digest), "APK 清单与 GitHub 发布校验值不一致")
        return release
    }

    private fun getAsset(response: JSONObject, tag: String, name: String, max: Long): ReleaseAsset {
        val assets = response.getJSONArray("assets")
        val matching = (0 until assets.length()).map { assets.getJSONObject(it) }.filter { it.optString("name") == name }
        rejectUnless(matching.size == 1, "指定发布缺少唯一的 $name 文件")
        val asset = matching.single()
        val canonical = ReleaseUrls.asset(tag, name)
        rejectUnless(asset.optString("state") == "uploaded" && asset.optString("browser_download_url") == canonical.toString(),
            "GitHub 发布文件地址或状态无效")
        val size = checkedInteger(asset, "size")
        rejectUnless(size in 1..max, "GitHub 发布文件大小无效")
        val hash = if (!asset.has("digest") || asset.isNull("digest")) null else {
            val raw = asset.getString("digest").lowercase(Locale.ROOT)
            rejectUnless(raw.startsWith("sha256:") && SHA256_HEX.matches(raw.removePrefix("sha256:")), "GitHub 发布文件摘要不受支持")
            raw.removePrefix("sha256:")
        }
        return ReleaseAsset(name, size, hash, canonical)
    }

    private suspend fun readBytes(uri: URI, accept: String, limit: Long, expected: Long? = null): ByteArray {
        val out = ByteArrayOutputStream()
        http.get(uri, accept) { input, length ->
            rejectUnless(length == null || length in 1..limit, "更新清单过大或为空")
            if (expected != null) rejectUnless(length == null || expected == length, "更新清单下载大小不一致")
            val bytes = copyBounded(input, out, limit, expected)
            rejectUnless(bytes > 0L, "更新清单为空")
        }
        return out.toByteArray()
    }

    /** Stage to a caller-owned private temp file only; the file is never published before checks. */
    suspend fun download(release: PreviewRelease, temp: File, progress: (Long) -> Unit) {
        val hash = MessageDigest.getInstance("SHA-256")
        try {
            http.get(ReleaseUrls.asset(release.tag, APK_ASSET), "application/octet-stream") { input, length ->
                rejectUnless(length == null || length == release.size, "APK 下载大小与发布清单不符")
                FileOutputStream(temp).use { output ->
                    copyBounded(input, output, release.size, release.size, hash, progress)
                    output.fd.sync()
                }
            }
            rejectUnless(temp.length() == release.size && hex(hash.digest()) == release.sha256, "APK SHA-256 校验失败")
        } catch (error: Throwable) {
            temp.delete()
            throw error
        }
    }
}

internal suspend fun copyBounded(input: InputStream, output: OutputStream?, max: Long,
                                  expected: Long? = null, hash: MessageDigest? = null, progress: (Long) -> Unit = {}): Long {
    val buffer = ByteArray(32 * 1024)
    var count = 0L
    while (true) {
        currentCoroutineContext().ensureActive()
        val n = input.read(buffer)
        if (n < 0) break
        count += n
        rejectUnless(count <= max, "更新下载文件超出声明大小")
        output?.write(buffer, 0, n)
        hash?.update(buffer, 0, n)
        progress(count)
    }
    rejectUnless(expected == null || expected == count, "更新下载文件不完整")
    return count
}

internal fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(Locale.ROOT, it) }
internal fun digest(bytes: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").digest(bytes))
