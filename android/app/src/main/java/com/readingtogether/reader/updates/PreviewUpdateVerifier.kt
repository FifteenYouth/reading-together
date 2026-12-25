package com.readingtogether.reader.updates

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

internal const val CHANNEL_META = "com.readingtogether.reader.PREVIEW_UPDATE_CHANNEL"
internal data class ApkIdentity(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val certificates: Set<String>,
    val previewChannel: Boolean,
    val debuggable: Boolean
)

internal fun verifyIdentities(installed: ApkIdentity, candidate: ApkIdentity, release: PreviewRelease) {
    rejectUnless(installed.packageName == CHANNEL_PACKAGE && installed.previewChannel && !installed.debuggable,
        "当前应用不属于正式签名的预览更新频道")
    rejectUnless(candidate.packageName == installed.packageName && candidate.packageName == release.packageName,
        "APK 包名与当前预览应用不一致")
    rejectUnless(isNewerVersion(release, installed.versionCode, installed.versionName) && candidate.versionCode == release.versionCode &&
        candidate.versionName == release.versionName, "APK 版本不一致或不是升级版本")
    rejectUnless(candidate.previewChannel && !candidate.debuggable, "APK 不属于指定的自动更新频道")
    // Exact current certificate set, no tolerance for unknown signers or key rotations.
    rejectUnless(installed.certificates == setOf(CHANNEL_SIGNER_SHA256) && candidate.certificates == installed.certificates,
        "APK 签名证书与当前安装版本不一致，已拒绝安装")
}

internal class PreviewUpdateVerifier(private val context: Context) {
    private val pm = context.packageManager
    @Suppress("DEPRECATION")
    private val flags: Int get() = PackageManager.GET_META_DATA or
        (if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)

    @Suppress("DEPRECATION")
    fun installed(): ApkIdentity = identity(pm.getPackageInfo(context.packageName, flags))

    @Suppress("DEPRECATION")
    private fun identity(info: PackageInfo): ApkIdentity {
        val certs = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        val app = info.applicationInfo
        return ApkIdentity(info.packageName.orEmpty(), if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong(),
            info.versionName.orEmpty(), certs?.map { digest(it.toByteArray()) }?.toSet().orEmpty(),
            app?.metaData?.getBoolean(CHANNEL_META, false) == true, (app?.flags ?: 0) and ApplicationInfo.FLAG_DEBUGGABLE != 0)
    }

    suspend fun verify(file: File, release: PreviewRelease) {
        rejectUnless(file.isFile && file.length() == release.size, "APK 不完整，必须重新下载")
        val hash = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { copyBounded(it, null, release.size, release.size, hash) }
        rejectUnless(hex(hash.digest()) == release.sha256, "APK SHA-256 校验失败")
        @Suppress("DEPRECATION") val archive = pm.getPackageArchiveInfo(file.absolutePath, flags)
            ?: throw UpdateRejected("无法解析或验证下载的 APK")
        verifyIdentities(installed(), identity(archive), release)
    }
}

/** Non-backed-up internal staging. A process death before metadata commit never trusts an APK. */
internal class PreviewStage(context: Context) {
    private val dir = File(context.noBackupFilesDir, "preview_update").apply { mkdirs() }
    val apk = File(dir, APK_ASSET)
    private val meta = AtomicFile(File(dir, "verified.json"))
    fun cleanParts() { dir.listFiles()?.filter { it.name.startsWith("download_") && it.name.endsWith(".apk") }?.forEach { it.delete() } }
    fun newTemp(): File = File.createTempFile("download_", ".apk", dir)
    fun read(): PreviewRelease? = try {
        val json = JSONObject(meta.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() })
        PreviewRelease.fromJson(json, "v${json.getString("versionName")}")
    } catch (_: Exception) { null }

    fun publish(temp: File, release: PreviewRelease) {
        rejectUnless(temp.parentFile == dir && temp.length() == release.size && temp.renameTo(apk), "无法保存已验证的更新文件")
        val stream = meta.startWrite()
        try {
            stream.write(release.toJson().toString().toByteArray(Charsets.UTF_8))
            meta.finishWrite(stream)
        } catch (failure: Throwable) {
            meta.failWrite(stream)
            // If metadata commit failed, never leave a mismatched trusted receipt.
            clear()
            throw failure
        }
    }
    fun clear() { meta.delete(); apk.delete(); cleanParts() }
}
