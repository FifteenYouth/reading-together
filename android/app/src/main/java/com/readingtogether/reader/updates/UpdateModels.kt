package com.readingtogether.reader.updates

import org.json.JSONObject
import java.util.Locale

/** Every screen consumes the same durable update coordinator, not its own downloader. */
enum class UpdatePhase {
    UNAVAILABLE, IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, READY, WAITING_IDLE,
    PERMISSION_REQUIRED, INSTALLING, APPROVAL_REQUIRED, INSTALLED, ERROR
}

data class PreviewUpdateState(
    val eligible: Boolean = false,
    val enabled: Boolean = false,
    val phase: UpdatePhase = UpdatePhase.UNAVAILABLE,
    val currentVersionName: String = "",
    val currentVersionCode: Long = 0,
    val releaseVersionName: String? = null,
    val releaseVersionCode: Long? = null,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val message: String? = null,
    val canRequestInstalls: Boolean = false
)

internal class UpdateRejected(message: String) : Exception(message)
internal fun rejectUnless(condition: Boolean, message: String) { if (!condition) throw UpdateRejected(message) }

internal const val CHANNEL_PACKAGE = "com.readingtogether.reader.preview3"
internal const val CHANNEL_SIGNER_SHA256 = "6df7f6ce45759b457169defd35a7c87149122fd8285b4e179a092e89eeaa7068"
internal const val APK_ASSET = "Vreso-preview.apk"
internal const val MANIFEST_ASSET = "Vreso-preview.json"
internal const val MAX_APK_BYTES = 256L * 1024 * 1024
internal const val MAX_MANIFEST_BYTES = 32L * 1024
internal val SHA256_HEX = Regex("[0-9a-f]{64}")
internal val STABLE_VERSION = Regex("(?:0|[1-9][0-9]{0,8})\\.(?:0|[1-9][0-9]{0,8})\\.(?:0|[1-9][0-9]{0,8})(?:\\.(?:0|[1-9][0-9]{0,8}))?")

internal data class PreviewRelease(
    val tag: String,
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val size: Long,
    val sha256: String
) {
    fun toJson(): JSONObject = JSONObject().put("schemaVersion", 1).put("packageName", packageName)
        .put("versionCode", versionCode).put("versionName", versionName).put("size", size)
        .put("sha256", sha256).put("assetName", APK_ASSET)

    companion object {
        fun fromJson(json: JSONObject, tag: String): PreviewRelease {
            rejectUnless(checkedInteger(json, "schemaVersion") == 1L, "不支持的更新清单格式")
            val packageName = json.getString("packageName")
            val version = json.getString("versionName")
            val code = checkedInteger(json, "versionCode")
            val size = checkedInteger(json, "size")
            val hash = json.getString("sha256").lowercase(Locale.ROOT)
            rejectUnless(packageName == CHANNEL_PACKAGE, "更新清单的应用包名与预览频道不符")
            rejectUnless(STABLE_VERSION.matches(version) && tag == "v$version", "更新版本与正式发布标签不符")
            rejectUnless(code > 0 && size in 1..MAX_APK_BYTES, "更新版本号或文件大小无效")
            rejectUnless(SHA256_HEX.matches(hash) && json.getString("assetName") == APK_ASSET, "更新清单校验值或文件名称无效")
            return PreviewRelease(tag, packageName, code, version, size, hash)
        }
    }
}

internal fun checkedInteger(json: JSONObject, key: String): Long {
    val value = json.get(key)
    rejectUnless(value is Number, "更新清单中的数字字段无效")
    value as Number
    val number = value.toLong()
    rejectUnless(value.toDouble().isFinite() && value.toDouble() == number.toDouble(), "更新清单中的数字字段无效")
    return number
}

internal fun isNewerVersion(release: PreviewRelease, currentCode: Long, currentName: String): Boolean {
    if (release.versionCode <= currentCode) return false
    // versionCode controls Android upgrades; also reject an obviously older stable semantic tag.
    if (STABLE_VERSION.matches(currentName)) {
        val offered = release.versionName.split('.').map(String::toLong)
        val installed = currentName.split('.').map(String::toLong)
        for (i in 0 until maxOf(offered.size, installed.size)) {
            val a = offered.getOrElse(i) { 0 }
            val b = installed.getOrElse(i) { 0 }
            if (a != b) {
                rejectUnless(a > b, "发布版本低于当前版本，已拒绝降级")
                break
            }
        }
    }
    return true
}
