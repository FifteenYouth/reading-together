package com.readingtogether.reader.updates

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import com.readingtogether.reader.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.UUID

internal const val CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000
private const val INSTALL_STATUS_ACTION = "com.readingtogether.reader.updates.INSTALL_STATUS"

internal data class InstallReceipt(val id: Int, val nonce: String, val versionCode: Long, val committed: Boolean,
                                   val createdAt: Long = System.currentTimeMillis()) {
    val callbackUri: String get() = "vresopreview-update://install/$id/$nonce"
    fun matches(intent: Intent): Boolean = intent.action == INSTALL_STATUS_ACTION && intent.dataString == callbackUri &&
        intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) == id &&
        (intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)?.let { it == CHANNEL_PACKAGE } ?: true)
}

internal fun eligiblePreview(flag: Boolean, identity: ApkIdentity): Boolean = flag && identity.previewChannel &&
    !identity.debuggable && identity.packageName == CHANNEL_PACKAGE && identity.certificates == setOf(CHANNEL_SIGNER_SHA256)

/** OS installation requires both a current route guard and the Activity's explicit idle/foreground barrier. */
internal fun installGate(eligible: Boolean, foreground: Boolean, idle: Boolean, guard: (() -> Boolean)?): Boolean =
    eligible && foreground && idle && runCatching { guard?.invoke() == true }.getOrDefault(false)

internal enum class IdleUpdateAction { NONE, CHECK, DOWNLOAD, INSTALL, ASK_PERMISSION }

/** Poll stale metadata even after success/permission waits or an explicitly suppressed release. */
internal fun idleUpdateAction(idleAllowed: Boolean, enabled: Boolean, explicitInstall: Boolean,
                              offeredVersion: Long?, verified: Boolean, suppressedVersion: Long, permissionGranted: Boolean,
                              lastCheck: Long, now: Long): IdleUpdateAction {
    if (!idleAllowed) return IdleUpdateAction.NONE
    val due = lastCheck <= 0L || now < lastCheck || now - lastCheck >= CHECK_INTERVAL_MS
    // Automatic work always refreshes stale release metadata first. Explicitly cancelled
    // version codes are not retried, but a future different release remains discoverable.
    if (enabled && !explicitInstall && due) return IdleUpdateAction.CHECK
    if (offeredVersion != null && (explicitInstall || enabled && suppressedVersion != offeredVersion)) {
        return if (!verified) IdleUpdateAction.DOWNLOAD else if (!permissionGranted) IdleUpdateAction.ASK_PERMISSION else IdleUpdateAction.INSTALL
    }
    if (explicitInstall && offeredVersion == null) return IdleUpdateAction.CHECK
    return IdleUpdateAction.NONE
}

/** Test seam exercises the same signed-channel gate and asynchronous recovery with a public
 * pinned identity and fault-injected storage. Production always uses the real package manager. */
internal data class PreviewUpdaterStartup(
    val channelEnabled: Boolean = BuildConfig.PREVIEW_UPDATE_CHANNEL,
    val identity: (Context) -> ApkIdentity = { PreviewUpdateVerifier(it).installed() },
    val preferences: (Context) -> SharedPreferences = { it.getSharedPreferences("preview_update_state", Context.MODE_PRIVATE) },
    val staging: (Context) -> PreviewStage = { PreviewStage(it) }
)

/**
 * Preview-only, one public repository, no account/WeRead/server credentials. MainActivity owns the
 * foreground/route/write-idle barrier; never commit from a worker or broadcast receiver.
 */
class PreviewUpdater private constructor(private val app: Context, private val startup: PreviewUpdaterStartup = PreviewUpdaterStartup()) {
    companion object {
        @Volatile private var singleton: PreviewUpdater? = null
        fun get(context: Context): PreviewUpdater = singleton ?: synchronized(this) {
            singleton ?: PreviewUpdater(context.applicationContext).also { singleton = it }
        }
        internal fun createForTest(context: Context, startup: PreviewUpdaterStartup): PreviewUpdater =
            PreviewUpdater(context.applicationContext, startup)
    }

    // Dispatch the optional controller after Activity construction, never reenter startup on Main.immediate.
    // A root coroutine failure in a SupervisorJob is otherwise forwarded to Android's fatal handler.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main + CoroutineExceptionHandler { _, failure ->
        if (failure !is CancellationException) {
            // Root coroutine failures can be reported from a worker dispatcher. Close the
            // volatile commit gate immediately; mutate coordinator fields only on Main.
            faulted = true
            if (Looper.myLooper() == Looper.getMainLooper()) failClosed()
            else Handler(Looper.getMainLooper()).post { failClosed() }
        }
    })
    private val verifier by lazy { PreviewUpdateVerifier(app) }
    private val installed = runCatching { startup.identity(app) }.getOrElse {
        ApkIdentity(app.packageName, 0L, "", emptySet(), false, true)
    }
    private val eligible = eligiblePreview(startup.channelEnabled, installed)
    private val prefs by lazy { startup.preferences(app) }
    private val stage by lazy { startup.staging(app) }
    private val github = GithubPreviewRelease()
    private val installer: PackageInstaller get() = app.packageManager.packageInstaller
    private val _state = MutableStateFlow(PreviewUpdateState(eligible = eligible,
        enabled = false, phase = if (eligible) UpdatePhase.IDLE else UpdatePhase.UNAVAILABLE,
        currentVersionName = installed.versionName, currentVersionCode = installed.versionCode,
        message = if (eligible) "正在准备更新组件" else "此构建未启用签名预览自动更新频道", canRequestInstalls = false))
    val state: StateFlow<PreviewUpdateState> = _state.asStateFlow()

    private var foreground = false
    private var idle = false
    private var commitGuard: (() -> Boolean)? = null
    private var initialized = false
    private var recovering = false
    @Volatile private var faulted = false
    private var retryAfterFault = false
    private val queuedStatuses = ArrayDeque<Intent>()
    private var candidate: PreviewRelease? = null
    private var ready: PreviewRelease? = null
    private var operation: Job? = null
    private var operationAuto = false
    private var userCancelled = false
    private var explicitInstall = false
    private var suppressedVersion = -1L
    private var receipt: InstallReceipt? = null
    private var approvalIntent: Intent? = null
    private var generation = 0L
    private var lastSessionPoll = 0L

    init {
        if (eligible) contain {
            beginRecovery()
            scope.launch {
                while (isActive) {
                    delay(60_000L)
                    pump()
                }
            }
        }
    }

    private data class StartupState(val enabled: Boolean, val suppressed: Long, val receipt: InstallReceipt?)

    private fun beginRecovery() {
        if (!eligible || recovering || operation != null) return
        retryAfterFault = false
        faulted = false
        initialized = false
        recovering = true
        setPhase(UpdatePhase.IDLE, "正在准备更新组件")
        scope.launch {
            try {
                // Typed preference reads and file creation can fail on real devices. They are
                // deliberately outside Activity construction and inside the same failure boundary.
                val stored = withContext(Dispatchers.IO) {
                    StartupState(prefs.getBoolean("enabled", true), prefs.getLong("suppressed_version", -1L), loadReceipt())
                }
                suppressedVersion = stored.suppressed
                receipt = stored.receipt
                _state.update { it.copy(enabled = stored.enabled, canRequestInstalls = permissionGranted()) }
                recover()
                _state.update { if (it.phase == UpdatePhase.IDLE && it.message == "正在准备更新组件") it.copy(message = null) else it }
                initialized = true
                while (queuedStatuses.isNotEmpty()) handleInstallStatus(queuedStatuses.removeFirst())
                if (!faulted) pump()
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { failClosed() }
            catch (_: LinkageError) { failClosed() }
            catch (_: OutOfMemoryError) { failClosed() }
            finally { recovering = false }
        }
    }

    /** Optional updater failures must not stop the library/reader or implicitly enable a retry. */
    private fun failClosed() {
        faulted = true
        initialized = false
        idle = false
        explicitInstall = false
        // Retain a committed OS receipt; its callback remains verifiable. No new install can start.
        if (receipt?.committed != true) operation?.cancel()
        _state.update { it.copy(enabled = false, phase = UpdatePhase.ERROR,
            message = "更新组件暂时不可用，已暂停更新。阅读不受影响，可在设置中重试。") }
    }

    private inline fun contain(action: () -> Unit) {
        try { action() }
        catch (_: CancellationException) { /* closed route or app lifecycle */ }
        catch (_: Exception) { failClosed() }
        catch (_: LinkageError) { failClosed() }
        catch (_: OutOfMemoryError) { failClosed() }
    }

    /** Set/clear synchronously from MainActivity; null is a closed gate, never permission. */
    fun setCommitGuard(guard: (() -> Boolean)?) {
        commitGuard = guard
        if (eligible && initialized) pump()
    }

    fun setEnvironment(foreground: Boolean, safeIdle: Boolean) {
        this.foreground = foreground
        idle = foreground && safeIdle
        if (!eligible) return
        _state.update { it.copy(canRequestInstalls = permissionGranted()) }
        // A foreground reader or touch does not discard an already-started download. Only
        // pre-commit session preparation must pause for an unsafe route; automatic IO may
        // be cancelled if the entire Activity leaves the foreground.
        if (!idle && _state.value.phase == UpdatePhase.INSTALLING && receipt?.committed != true) operation?.cancel()
        else if (!foreground && operationAuto && receipt?.committed != true) operation?.cancel()
        pump()
    }

    fun setEnabled(enabled: Boolean) { contain { setEnabledInternal(enabled) } }
    private fun setEnabledInternal(enabled: Boolean) {
        if (!eligible || !initialized || faulted) return
        prefs.edit().putBoolean("enabled", enabled).apply()
        _state.update { it.copy(enabled = enabled) }
        if (!enabled) {
            explicitInstall = false
            if (operationAuto && receipt?.committed != true) operation?.cancel()
        } else pump()
    }

    fun checkNow() { contain { checkNowInternal() } }
    private fun checkNowInternal() { if (mayAct()) startCheck(auto = false) }
    fun downloadNow() { contain { downloadNowInternal() } }
    private fun downloadNowInternal() {
        if (!mayAct()) return
        val offered = candidate ?: run { startCheck(auto = false); return }
        if (ready != offered) startDownload(offered, auto = false)
        else setPhase(UpdatePhase.READY, "更新文件已通过校验")
    }
    fun installNow() { contain { installNowInternal() } }
    private fun installNowInternal() {
        if (!eligible || !initialized || receipt != null) return
        explicitInstall = true
        suppress(-1L)
        if (operation != null) return
        if (candidate == null) { startCheck(auto = false); return }
        if (ready != candidate) startDownload(candidate!!, auto = false)
        else if (!canCommit()) setPhase(UpdatePhase.WAITING_IDLE, "等待退出阅读或其他正在进行的操作后安装")
        else pump()
    }
    fun retry() { contain { retryInternal() } }
    private fun retryInternal() {
        if (!eligible) return
        if (faulted) {
            // Let a cancelled network/session coroutine finish its private cleanup before
            // reading or replacing its stage again. The user's explicit retry is not lost.
            if (_state.value.phase != UpdatePhase.ERROR) return
            if (operation != null) retryAfterFault = true else beginRecovery()
            return
        }
        if (receipt != null || operation != null) return
        if (ready != null || candidate != null) installNow() else checkNow()
    }

    fun cancel() { contain { cancelInternal() } }
    private fun cancelInternal() {
        if (!eligible || !initialized || faulted) return
        explicitInstall = false
        userCancelled = true
        (candidate?.versionCode ?: receipt?.versionCode)?.let { suppress(it) }
        prefs.edit().putLong("last_check", System.currentTimeMillis()).apply()
        operation?.cancel()
        val active = receipt
        if (active != null && !abandon(active)) {
            _state.update { it.copy(message = "系统正在处理安装，当前无法取消") }
            return
        }
        if (active != null) clearReceipt(active)
        if (operation == null) setPhase(restingPhase(), "已取消更新操作")
    }

    /** The two external system screens are launched ONLY by a deliberate user tap. */
    fun openUnknownSourcesSettings(activity: Activity) { contain { openUnknownSourcesSettingsInternal(activity) } }
    private fun openUnknownSourcesSettingsInternal(activity: Activity) {
        if (!canExplicitlyLaunch(activity)) return
        try {
            activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")))
        } catch (_: Exception) { setPhase(UpdatePhase.PERMISSION_REQUIRED, "此设备限制了安装来源设置，请在系统应用权限中检查") }
    }

    fun confirmInstall(activity: Activity) { contain { confirmInstallInternal(activity) } }
    private fun confirmInstallInternal(activity: Activity) {
        if (!canExplicitlyLaunch(activity)) return
        val active = receipt ?: return
        val approval = approvalIntent
        if (approval == null) {
            // A process restart cannot safely serialize or replay a system capability. Abandon
            // only this app's recorded pending session and retry the verified file explicitly.
            if (abandon(active)) {
                clearReceipt(active)
                explicitInstall = true
                suppress(-1L)
                if (ready != null) setPhase(UpdatePhase.WAITING_IDLE, "将重新建立安全的安装会话")
                else setPhase(UpdatePhase.ERROR, "上次安装会话已结束，请重新下载")
                pump()
            } else _state.update { it.copy(message = "系统安装仍在进行，请稍后重试") }
            return
        }
        if (_state.value.phase != UpdatePhase.APPROVAL_REQUIRED) return
        try {
            val resolved = app.packageManager.resolveActivity(approval, 0)?.activityInfo?.applicationInfo
            val systemFlags = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
            rejectUnless(resolved != null && resolved.flags and systemFlags != 0, "拒绝非系统安装确认界面")
            // Recheck immediately before launching to prevent a stale Compose callback during reading.
            if (!canExplicitlyLaunch(activity)) return
            activity.startActivity(Intent(approval))
            setPhase(UpdatePhase.INSTALLING, "等待 Android 完成安装确认")
        } catch (_: Exception) { setPhase(UpdatePhase.APPROVAL_REQUIRED, "无法打开系统安装确认，请重试或取消") }
    }

    private fun permissionGranted(): Boolean = runCatching { app.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    private fun mayAct(): Boolean = eligible && initialized && !faulted && operation == null && receipt == null
    private fun canCommit(): Boolean = initialized && !faulted && installGate(eligible, foreground, idle, commitGuard)
    private fun canExplicitlyLaunch(activity: Activity): Boolean = eligible && initialized && !faulted && foreground && !activity.isFinishing &&
        !activity.isDestroyed && runCatching { commitGuard?.invoke() == true }.getOrDefault(false)
    private fun restingPhase(): UpdatePhase = if (ready != null) UpdatePhase.READY else if (candidate != null) UpdatePhase.AVAILABLE else UpdatePhase.IDLE
    private fun setPhase(phase: UpdatePhase, message: String? = null) = _state.update { it.copy(phase = phase, message = message) }
    private fun showRelease(release: PreviewRelease?) = _state.update { it.copy(releaseVersionName = release?.versionName,
        releaseVersionCode = release?.versionCode, downloadedBytes = if (ready == release && release != null) release.size else 0L,
        totalBytes = release?.size ?: 0L) }
    private fun suppress(code: Long) { suppressedVersion = code; prefs.edit().putLong("suppressed_version", code).apply() }

    private suspend fun recover() {
        val before = generation
        if (receipt?.versionCode?.let { it <= installed.versionCode } == true) {
            receipt?.let { clearReceipt(it) }
            prefs.edit().putLong("last_check", System.currentTimeMillis()).apply()
            withContext(Dispatchers.IO) { stage.clear() }
            if (before == generation) setPhase(UpdatePhase.INSTALLED, "预览应用已更新到 ${installed.versionName}")
        }
        val restored = withContext(Dispatchers.IO) {
            stage.cleanParts()
            val saved = stage.read()
            try {
                if (saved != null && isNewerVersion(saved, installed.versionCode, installed.versionName)) {
                    verifier.verify(stage.apk, saved)
                    saved
                } else { stage.clear(); null }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { stage.clear(); null }
        }
        if (before == generation) {
            candidate = restored; ready = restored
            showRelease(restored)
            val active = receipt
            if (active != null) {
                val info = runCatching { installer.getSessionInfo(active.id) }.getOrNull()
                if (info == null || !info.isSealed) {
                    if (info != null) abandon(active)
                    clearReceipt(active)
                    suppress(active.versionCode)
                    setPhase(restingPhase(), "上次安装未完成，请手动重试")
                } else setPhase(UpdatePhase.APPROVAL_REQUIRED,
                    "已恢复上次更新会话，等待系统处理；可手动继续或取消")
            } else if (restored != null) setPhase(UpdatePhase.READY, "已恢复并重新校验下载文件")
        }
        // Clear only unsealed sessions created by this app for this exact package that were
        // interrupted before their private receipt could be written. Never touch other packages.
        runCatching { installer.mySessions.filter { it.appPackageName == CHANNEL_PACKAGE && it.sessionId != receipt?.id && !it.isSealed }
            .forEach { installer.abandonSession(it.sessionId) } }
    }

    private fun pump() { contain { pumpInternal() } }
    private fun pumpInternal() {
        if (!eligible || !initialized || faulted || operation != null) return
        if (receipt != null) { pollSession(); return }
        val offered = candidate
        when (idleUpdateAction(canCommit(), _state.value.enabled, explicitInstall, offered?.versionCode,
            offered != null && ready == offered, suppressedVersion, permissionGranted(),
            prefs.getLong("last_check", 0L), System.currentTimeMillis())) {
            IdleUpdateAction.CHECK -> startCheck(auto = !explicitInstall)
            IdleUpdateAction.DOWNLOAD -> startDownload(requireNotNull(offered), auto = !explicitInstall)
            IdleUpdateAction.INSTALL -> startInstall(requireNotNull(offered), auto = !explicitInstall)
            IdleUpdateAction.ASK_PERMISSION -> _state.update { it.copy(canRequestInstalls = false, phase = UpdatePhase.PERMISSION_REQUIRED,
                message = "需要在 Android 设置中允许本应用安装更新") }
            IdleUpdateAction.NONE -> Unit
        }
    }

    private fun pollSession() {
        val active = receipt ?: return
        if (!foreground) return
        val elapsed = SystemClock.elapsedRealtime()
        if (elapsed - lastSessionPoll < 5_000L) return
        lastSessionPoll = elapsed
        val info = runCatching { installer.getSessionInfo(active.id) }.getOrElse { return }
        if (info == null || !info.isSealed) {
            // The process can miss a terminal callback when the system stops it for replacement.
            val current = runCatching { verifier.installed() }.getOrNull()
            if ((current?.versionCode ?: 0) >= active.versionCode) {
                clearReceipt(active); candidate = null; ready = null; explicitInstall = false
                prefs.edit().putLong("last_check", System.currentTimeMillis()).apply()
                scope.launch(Dispatchers.IO) { runCatching { stage.clear() } }
                _state.update { it.copy(currentVersionName = current!!.versionName, currentVersionCode = current.versionCode,
                    phase = UpdatePhase.INSTALLED, message = "更新已安装，重新打开应用即可使用") }
            } else if (info == null || abandon(active)) {
                clearReceipt(active); explicitInstall = false; suppress(active.versionCode)
                setPhase(UpdatePhase.ERROR, "上次系统安装会话已结束，请手动重试")
            }
        } else if (_state.value.phase == UpdatePhase.INSTALLING &&
            System.currentTimeMillis() - active.createdAt >= 2L * 60 * 1000) {
            // On a lost/cancelled OS confirmation, leave the user an actionable recovery route
            // instead of reporting a permanent busy state. Never launch it automatically.
            setPhase(UpdatePhase.APPROVAL_REQUIRED, "系统安装尚未完成，可继续确认或取消")
        }
    }

    private fun startTask(auto: Boolean, task: suspend () -> Unit) {
        if (operation != null || receipt != null) return
        operationAuto = auto
        userCancelled = false
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try { task() }
            catch (cancel: CancellationException) {
                if (!faulted && receipt == null) {
                    if (candidate == null && auto && !userCancelled && _state.value.enabled) prefs.edit().remove("last_check").apply()
                    setPhase(restingPhase(), "更新已暂停")
                }
                throw cancel
            } catch (memory: OutOfMemoryError) {
                if (!faulted) {
                    explicitInstall = false
                    candidate?.let { suppress(it.versionCode) }
                    setPhase(UpdatePhase.ERROR, "设备可用内存不足，未安装更新")
                }
            } catch (err: Exception) {
                if (!faulted) {
                    explicitInstall = false
                    candidate?.let { suppress(it.versionCode) }
                    setPhase(UpdatePhase.ERROR, (err as? UpdateRejected)?.message ?: "更新失败，请检查网络、存储空间或稍后重试")
                }
            }
        }
        operation = job
        // Also runs when cancellation wins before the lazy job's body ever starts. Post
        // cleanup to Main after all IO/finally blocks complete; don't let a stale job clear a new one.
        job.invokeOnCompletion {
            scope.launch {
                if (operation === job) {
                    operation = null
                    operationAuto = false
                    if (faulted && retryAfterFault) beginRecovery()
                    else if (!job.isCancelled && !faulted) pump()
                }
            }
        }
        job.start()
    }

    private fun startCheck(auto: Boolean) = startTask(auto) {
        val previousCheck = prefs.getLong("last_check", 0L)
        prefs.edit().putLong("last_check", System.currentTimeMillis()).apply()
        setPhase(UpdatePhase.CHECKING, "正在检查 GitHub 正式发布")
        val offered = try { withContext(Dispatchers.IO) { github.latest() } }
        catch (cancel: CancellationException) {
            if (!faulted && !userCancelled) prefs.edit().putLong("last_check", previousCheck).apply()
            throw cancel
        }
        if (!isNewerVersion(offered, installed.versionCode, installed.versionName)) {
            candidate = null; ready = null; explicitInstall = false
            withContext(Dispatchers.IO) { stage.clear() }
            showRelease(null)
            setPhase(UpdatePhase.UP_TO_DATE, "当前已是最新版本，不会降级")
            return@startTask
        }
        if (ready != offered) {
            ready = null
            withContext(Dispatchers.IO) { stage.clear() }
        }
        candidate = offered
        // A manual check/download does not revoke an earlier cancellation of this exact version.
        // Only the explicit install/retry action clears suppression.
        showRelease(offered)
        setPhase(if (ready == offered) UpdatePhase.READY else UpdatePhase.AVAILABLE, "找到预览版本 ${offered.versionName}")
    }

    private fun startDownload(release: PreviewRelease, auto: Boolean) = startTask(auto) {
        showRelease(release)
        setPhase(UpdatePhase.DOWNLOADING, "正在下载并校验 APK")
        withContext(Dispatchers.IO) {
            val temp = stage.newTemp()
            try {
                var last = 0L
                github.download(release, temp) { bytes ->
                    if (bytes == release.size || bytes - last >= 128 * 1024) {
                        last = bytes
                        _state.update { if (it.phase == UpdatePhase.DOWNLOADING) it.copy(downloadedBytes = bytes) else it }
                    }
                }
                verifier.verify(temp, release)
                stage.publish(temp, release)
            } finally { temp.delete() }
        }
        ready = release
        showRelease(release)
        setPhase(UpdatePhase.READY, "APK 大小、SHA-256、包名、版本及签名均已校验")
    }

    private fun startInstall(release: PreviewRelease, auto: Boolean) = startTask(auto) {
        if (!canCommit()) { setPhase(UpdatePhase.WAITING_IDLE, "等待应用空闲后安装"); return@startTask }
        if (!permissionGranted()) { setPhase(UpdatePhase.PERMISSION_REQUIRED, "请允许本应用安装更新"); return@startTask }
        setPhase(UpdatePhase.INSTALLING, "正在准备 Android 安装会话")
        // Verify again after any process restart or time spent waiting for the idle barrier.
        withContext(Dispatchers.IO) { verifier.verify(stage.apk, release) }
        if (!canCommit()) { setPhase(UpdatePhase.WAITING_IDLE, "等待应用空闲后安装"); return@startTask }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(CHANNEL_PACKAGE)
            setSize(release.size)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            if (Build.VERSION.SDK_INT >= 33) setPackageSource(PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE)
        }
        val id = installer.createSession(params)
        val record = InstallReceipt(id, UUID.randomUUID().toString(), release.versionCode, false)
        var committed = false
        try {
            saveReceipt(record)
            withContext(Dispatchers.IO) {
                val hash = MessageDigest.getInstance("SHA-256")
                installer.openSession(id).use { session ->
                    session.openWrite("base.apk", 0, release.size).use { output ->
                        stage.apk.inputStream().use { copyBounded(it, output, release.size, release.size, hash) }
                        rejectUnless(hex(hash.digest()) == release.sha256, "安装会话的 APK 校验失败")
                        session.fsync(output)
                    }
                }
            }
            // This executes on Main, adjacent to commit, using a live guard supplied by Activity.
            if (!canCommit() || !permissionGranted()) {
                setPhase(if (permissionGranted()) UpdatePhase.WAITING_IDLE else UpdatePhase.PERMISSION_REQUIRED,
                    "等待应用空闲或系统安装权限")
                return@startTask
            }
            val callback = PendingIntent.getBroadcast(app, id,
                Intent(app, PreviewInstallReceiver::class.java).setAction(INSTALL_STATUS_ACTION).setData(Uri.parse(record.callbackUri)),
                PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0))
            installer.openSession(id).use { session ->
                if (!canCommit() || !permissionGranted()) {
                    setPhase(UpdatePhase.WAITING_IDLE, "等待应用空闲后安装")
                    return@startTask
                }
                saveReceipt(record.copy(committed = true))
                session.commit(callback.intentSender)
                committed = true
            }
            explicitInstall = false
            setPhase(UpdatePhase.INSTALLING, "已提交安装，等待 Android 完成校验")
        } finally {
            if (!committed) {
                abandon(record)
                if (receipt?.id == record.id) clearReceipt(record)
            }
        }
    }

    internal fun handleInstallStatus(intent: Intent) { contain { handleInstallStatusInternal(intent) } }
    private fun handleInstallStatusInternal(intent: Intent) {
        if (!eligible) return
        if (recovering && !initialized) {
            // The receiver may be the first entry point after process death. Do not lose a real
            // status while the persisted nonce/session is being read, or trust it before that read.
            if (intent.action == INSTALL_STATUS_ACTION && queuedStatuses.size < 4) queuedStatuses.addLast(Intent(intent))
            return
        }
        val active = receipt ?: return
        if (!active.committed || !active.matches(intent)) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, Int.MIN_VALUE)
        if (status == Int.MIN_VALUE) return
        generation++
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                approvalIntent = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
                setPhase(UpdatePhase.APPROVAL_REQUIRED, "Android 要求确认安装，请在应用空闲时点击确认")
            }
            PackageInstaller.STATUS_SUCCESS -> {
                clearReceipt(active); approvalIntent = null; candidate = null; ready = null; explicitInstall = false
                prefs.edit().putLong("last_check", System.currentTimeMillis()).apply()
                scope.launch(Dispatchers.IO) { runCatching { stage.clear() } }
                setPhase(UpdatePhase.INSTALLED, "更新已安装，重新打开应用即可使用")
            }
            else -> {
                clearReceipt(active); approvalIntent = null; explicitInstall = false; suppress(active.versionCode)
                setPhase(UpdatePhase.ERROR, when (status) {
                    PackageInstaller.STATUS_FAILURE_ABORTED -> "安装已取消，已保留通过校验的下载文件"
                    PackageInstaller.STATUS_FAILURE_STORAGE -> "系统存储空间不足，请清理后重试"
                    PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "系统拒绝不兼容的更新，未修改原应用"
                    PackageInstaller.STATUS_FAILURE_BLOCKED -> "Android 或设备管理策略阻止安装，请检查系统设置"
                    else -> "Android 安装未完成（状态 $status），请手动重试"
                })
            }
        }
    }

    internal fun closeForTest() { scope.cancel() }

    private fun loadReceipt(): InstallReceipt? {
        val id = prefs.getInt("session_id", -1)
        val nonce = prefs.getString("session_nonce", "").orEmpty()
        val code = prefs.getLong("session_version", -1)
        if (id < 0 || nonce.isBlank() || code <= 0) return null
        return InstallReceipt(id, nonce, code, prefs.getBoolean("session_committed", false), prefs.getLong("session_time", 0L))
    }

    private fun saveReceipt(record: InstallReceipt) {
        rejectUnless(prefs.edit().putInt("session_id", record.id).putString("session_nonce", record.nonce)
            .putLong("session_version", record.versionCode).putBoolean("session_committed", record.committed)
            .putLong("session_time", record.createdAt).commit(),
            "无法持久保存安全安装会话")
        receipt = record
    }

    private fun clearReceipt(record: InstallReceipt) {
        if (receipt?.id != record.id || receipt?.nonce != record.nonce) return
        prefs.edit().remove("session_id").remove("session_nonce").remove("session_version").remove("session_committed").remove("session_time").commit()
        receipt = null; approvalIntent = null
    }

    private fun abandon(record: InstallReceipt): Boolean = runCatching {
        val info = installer.getSessionInfo(record.id)
        if (info == null) true
        else if (info.appPackageName != CHANNEL_PACKAGE) false
        else { installer.abandonSession(record.id); true }
    }.getOrDefault(false)
}
