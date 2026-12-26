package com.readingtogether.reader.updates

import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import com.readingtogether.reader.BuildConfig
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.net.URI

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class PreviewUpdateSecurityTest {
    @get:Rule val temp = TemporaryFolder()
    private val apkBytes = "synthetic fixture bytes for release metadata and SHA validation".encodeToByteArray()
    private val tag = "v0.2.5"
    private val release = PreviewRelease(tag, CHANNEL_PACKAGE, 7, "0.2.5", apkBytes.size.toLong(), digest(apkBytes))
    private val installed = ApkIdentity(CHANNEL_PACKAGE, 6, "0.2.4", setOf(CHANNEL_SIGNER_SHA256), true, false)

    private class MemoryHttp(private val responses: Map<URI, Pair<ByteArray, Long?>>) : ReleaseHttp {
        val calls = mutableListOf<URI>()
        override suspend fun get(uri: URI, accept: String, consume: suspend (InputStream, Long?) -> Unit) {
            calls += uri
            val (bytes, length) = responses.getValue(uri)
            ByteArrayInputStream(bytes).use { consume(it, length) }
        }
    }

    private fun metadata(manifestBytes: ByteArray, withDigests: Boolean = true): JSONObject {
        fun asset(name: String, data: ByteArray) = JSONObject().put("name", name).put("size", data.size)
            .put("state", "uploaded").put("browser_download_url", ReleaseUrls.asset(tag, name).toString())
            .put("digest", if (withDigests) "sha256:${digest(data)}" else JSONObject.NULL)
        return JSONObject().put("draft", false).put("prerelease", false).put("tag_name", tag)
            .put("assets", JSONArray().put(asset(APK_ASSET, apkBytes)).put(asset(MANIFEST_ASSET, manifestBytes)))
    }

    private fun http(manifest: JSONObject = release.toJson(), metadataChange: (JSONObject) -> Unit = {},
                     withDigests: Boolean = true, binary: ByteArray = apkBytes): MemoryHttp {
        val bytes = manifest.toString().encodeToByteArray()
        val report = metadata(bytes, withDigests).also(metadataChange).toString().encodeToByteArray()
        return MemoryHttp(mapOf(URI(ReleaseUrls.LATEST) to (report to report.size.toLong()),
            ReleaseUrls.asset(tag, MANIFEST_ASSET) to (bytes to bytes.size.toLong()),
            ReleaseUrls.asset(tag, APK_ASSET) to (binary to binary.size.toLong())))
    }

    @Test fun threePartVersionCanUpgradeToFourPartHotfix() {
        val next = release.copy(tag = "v0.2.10.1", versionCode = 13, versionName = "0.2.10.1")
        val parsed = PreviewRelease.fromJson(next.toJson(), next.tag)
        val current = installed.copy(versionCode = 12, versionName = "0.2.10")
        verifyIdentities(current, current.copy(versionCode = 13, versionName = next.versionName), parsed)
        for (name in listOf(APK_ASSET, MANIFEST_ASSET)) {
            val url = ReleaseUrls.asset(parsed.tag, name)
            ReleaseUrls.validateStart(url, url)
        }
        assertFalse(isNewerVersion(parsed, 13, "0.2.10.1"))
        assertTrue(isNewerVersion(parsed.copy(versionCode = 14, versionName = "0.2.11"), 13, "0.2.10.1"))
    }

    @Test fun stableReleaseAndDownloadCrossCheckOfficialDigests() = runBlocking {
        val mock = http()
        val client = GithubPreviewRelease(mock)
        val offered = client.latest()
        assertEquals(release, offered)
        assertEquals(listOf(URI(ReleaseUrls.LATEST), ReleaseUrls.asset(tag, MANIFEST_ASSET)), mock.calls)
        val file = temp.newFile("staged.apk")
        val progress = mutableListOf<Long>()
        client.download(offered, file) { progress += it }
        assertArrayEquals(apkBytes, file.readBytes())
        assertEquals(release.size, progress.last())
        assertEquals(ReleaseUrls.asset(tag, APK_ASSET), mock.calls.last())
        // Missing old GitHub digest is allowed only when manifest and downloaded APK still validate.
        val old = GithubPreviewRelease(http(withDigests = false))
        assertEquals(release, old.latest())
        old.download(release, file) {}
        assertArrayEquals(apkBytes, file.readBytes())
    }

    @Test fun malformedReleaseMetadataAndManifestsAreRejectedBeforeDownloadingApk() = runBlocking {
        val malformed = listOf<MemoryHttp>(
            http(metadataChange = { it.put("draft", true) }),
            http(metadataChange = { it.put("prerelease", true) }),
            http(metadataChange = { it.put("tag_name", "v0.2.5-beta") }),
            http(metadataChange = { it.getJSONArray("assets").getJSONObject(0).put("digest", "sha256:${"0".repeat(64)}") }),
            http(metadataChange = { it.getJSONArray("assets").getJSONObject(1).put("digest", "sha256:${"0".repeat(64)}") }),
            http(metadataChange = { it.getJSONArray("assets").getJSONObject(0).put("browser_download_url", "https://github.com/evil/other/releases/download/v0.2.5/$APK_ASSET") }),
            http(metadataChange = { it.getJSONArray("assets").getJSONObject(0).put("state", "new") }),
            http(metadataChange = { it.getJSONArray("assets").put(it.getJSONArray("assets").getJSONObject(0)) }),
            http(metadataChange = { it.getJSONArray("assets").getJSONObject(0).put("size", MAX_APK_BYTES + 1) }),
            http(release.toJson().put("packageName", "com.other.app")),
            http(release.toJson().put("versionName", "0.3.0")),
            http(release.toJson().put("assetName", "other.apk")),
            http(release.toJson().put("schemaVersion", 2)),
            http(release.toJson().put("size", 999L)),
            http(release.toJson().put("sha256", "not-a-digest")),
            http(release.toJson().put("versionCode", -1)),
            http(release.toJson().put("versionCode", 7.5))
        )
        for (mock in malformed) {
            assertTrue(runCatching { GithubPreviewRelease(mock).latest() }.isFailure)
            assertFalse(mock.calls.contains(ReleaseUrls.asset(tag, APK_ASSET)))
        }
    }

    @Test fun truncatedOversizedAndTamperedApksNeverRemainStaged() = runBlocking {
        val wrongHash = apkBytes.clone().also { it[0] = (it[0].toInt() xor 1).toByte() }
        for (binary in listOf(wrongHash, apkBytes.copyOf(apkBytes.size - 1), apkBytes + byteArrayOf(1))) {
            val file = temp.newFile("bad-${binary.size}-${binary[0]}.apk")
            val client = GithubPreviewRelease(http(binary = binary))
            assertTrue(runCatching { client.download(release, file) {} }.isFailure)
            assertFalse(file.exists())
        }
        // If no length header is available, the bounded stream check still rejects excess bytes.
        val noHeader = MemoryHttp(mapOf(ReleaseUrls.asset(tag, APK_ASSET) to ((apkBytes + byteArrayOf(1)) to null)))
        val file = temp.newFile("chunked.apk")
        assertTrue(runCatching { GithubPreviewRelease(noHeader).download(release, file) {} }.isFailure)
        assertFalse(file.exists())
    }

    @Test fun redirectPolicyRejectsCleartextLookalikesCredentialsAndUnrelatedRepos() {
        val original = ReleaseUrls.asset(tag, APK_ASSET)
        assertEquals("release-assets.githubusercontent.com", ReleaseUrls.redirect(original,
            "https://release-assets.githubusercontent.com/github-production-release-asset-123?a=temporary", original).host)
        for (location in listOf(
            "http://release-assets.githubusercontent.com/asset", "https://release-assets.githubusercontent.com.evil.test/asset",
            "https://release-assets.githubusercontent.com@evil.test/asset", "https://a:b@release-assets.githubusercontent.com/asset",
            "https://release-assets.githubusercontent.com:444/asset", "https://github.com/evil/other/releases/download/v0.2.5/a.apk",
            "https://api.github.com/repos/evil/other/releases/latest", "https://127.0.0.1/asset", "file:///sdcard/file.apk",
            "https://release-assets.githubusercontent.com/asset#fragment"
        )) assertTrue(location, runCatching { ReleaseUrls.redirect(original, location, original) }.isFailure)
        val latest = URI(ReleaseUrls.LATEST)
        assertTrue(runCatching { ReleaseUrls.redirect(latest, "https://api.github.com/repos/another/repo/releases/latest", latest) }.isFailure)
        val unrelated = URI("https://github.com/other/repo/releases/download/v0.2.5/$APK_ASSET")
        assertTrue(runCatching { ReleaseUrls.validateStart(unrelated, unrelated) }.isFailure)
    }

    @Test fun exactPinnedCertificateAndChannelPackageAreRequiredForAnUpgrade() {
        val next = installed.copy(versionCode = 7, versionName = "0.2.5")
        verifyIdentities(installed, next, release)
        assertTrue(eligiblePreview(true, installed))
        assertFalse(eligiblePreview(false, installed))
        assertFalse(eligiblePreview(true, installed.copy(packageName = "com.readingtogether.reader")))
        assertFalse(eligiblePreview(true, installed.copy(certificates = setOf("other"))))
        assertFalse(eligiblePreview(true, installed.copy(debuggable = true)))
        for (bad in listOf(next.copy(packageName = "other"), next.copy(versionCode = 6), next.copy(versionName = "0.2.6"),
            next.copy(certificates = emptySet()), next.copy(certificates = setOf("wrong")),
            next.copy(certificates = setOf(CHANNEL_SIGNER_SHA256, "extra")), next.copy(previewChannel = false), next.copy(debuggable = true))) {
            assertTrue(runCatching { verifyIdentities(installed, bad, release) }.isFailure)
        }
        assertFalse(isNewerVersion(release.copy(versionCode = 6), 6, "0.2.4"))
        assertTrue(runCatching { isNewerVersion(release.copy(versionName = "0.2.3"), 6, "0.2.4") }.isFailure)
    }

    @Test fun privateStagingRecoveryAndLiveInstallGateAndCallbackScope() {
        val app = RuntimeEnvironment.getApplication()
        val stage = PreviewStage(app)
        val partial = stage.newTemp().apply { writeBytes(apkBytes.copyOf(5)) }
        stage.cleanParts()
        assertFalse(partial.exists())
        val verified = stage.newTemp().apply { writeBytes(apkBytes) }
        stage.publish(verified, release)
        assertTrue(stage.apk.absolutePath.startsWith(app.noBackupFilesDir.absolutePath))
        assertEquals(release, PreviewStage(app).read())
        assertArrayEquals(apkBytes, stage.apk.readBytes())
        stage.clear()
        assertNull(stage.read()); assertFalse(stage.apk.exists())
        var open = true
        assertTrue(installGate(true, true, true) { open })
        open = false // Live transition starts after the previous route snapshot.
        assertFalse(installGate(true, true, true) { open })
        assertFalse(installGate(true, true, true, null))
        assertFalse(installGate(true, false, true) { true })
        assertFalse(installGate(true, true, false) { true })
        assertFalse(installGate(false, true, true) { true })
        val record = InstallReceipt(12, "private-nonce", 7, true)
        val valid = Intent("com.readingtogether.reader.updates.INSTALL_STATUS").setData(Uri.parse(record.callbackUri))
            .putExtra(PackageInstaller.EXTRA_SESSION_ID, 12).putExtra(PackageInstaller.EXTRA_PACKAGE_NAME, CHANNEL_PACKAGE)
        assertTrue(record.matches(valid))
        assertFalse(record.matches(Intent(valid).setData(Uri.parse("vresopreview-update://install/12/wrong"))))
        assertFalse(record.matches(Intent(valid).putExtra(PackageInstaller.EXTRA_SESSION_ID, 13)))
        assertFalse(record.matches(Intent(valid).putExtra(PackageInstaller.EXTRA_PACKAGE_NAME, "other.package")))
        assertFalse(record.matches(Intent(valid).setAction("unrelated")))
    }

    @Test fun periodicIdlePolicyKeepsLookingForNewReleasesWithoutRetryingSuppressedVersion() {
        val now = 10 * CHECK_INTERVAL_MS
        val stale = now - CHECK_INTERVAL_MS
        val recent = now - 500
        // After a successful install or a cancelled attempt there may be no candidate; either
        // way a six-hour timer can discover the next GitHub release.
        assertEquals(IdleUpdateAction.CHECK, idleUpdateAction(true, true, false, null, false, -1, true, stale, now))
        assertEquals(IdleUpdateAction.NONE, idleUpdateAction(true, true, false, null, false, -1, true, recent, now))
        assertEquals(IdleUpdateAction.NONE, idleUpdateAction(true, true, false, 7, true, 7, true, recent, now))
        assertEquals(IdleUpdateAction.CHECK, idleUpdateAction(true, true, false, 7, true, 7, true, stale, now))
        assertEquals(IdleUpdateAction.DOWNLOAD, idleUpdateAction(true, true, false, 8, false, 7, true, recent, now))
        assertEquals(IdleUpdateAction.CHECK, idleUpdateAction(true, true, false, 7, true, -1, false, stale, now))
        assertEquals(IdleUpdateAction.ASK_PERMISSION, idleUpdateAction(true, true, false, 7, true, -1, false, recent, now))
        // Download may complete while reading, but not one install or permission prompt can begin.
        assertEquals(IdleUpdateAction.NONE, idleUpdateAction(false, true, true, 8, true, -1, true, recent, now))
        assertEquals(IdleUpdateAction.INSTALL, idleUpdateAction(true, true, true, 8, true, -1, true, recent, now))
        assertEquals(IdleUpdateAction.NONE, idleUpdateAction(true, false, false, 8, true, -1, true, stale, now))
        assertEquals(IdleUpdateAction.INSTALL, idleUpdateAction(true, false, true, 8, true, -1, true, stale, now))
    }

    @Test fun ordinaryDebugBuildHasNoUpdateChannelEvenWhenAskedToCheckOrInstall() {
        assertFalse(BuildConfig.PREVIEW_UPDATE_CHANNEL)
        val updater = PreviewUpdater.get(RuntimeEnvironment.getApplication())
        assertFalse(updater.state.value.eligible)
        updater.setEnabled(true)
        updater.setCommitGuard { true }
        updater.setEnvironment(true, true)
        updater.checkNow(); updater.downloadNow(); updater.installNow()
        assertEquals(UpdatePhase.UNAVAILABLE, updater.state.value.phase)
        assertFalse(updater.state.value.enabled)
    }
}
