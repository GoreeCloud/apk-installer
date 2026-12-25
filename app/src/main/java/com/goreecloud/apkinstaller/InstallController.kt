package com.goreecloud.apkinstaller

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageInstaller
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One staged APK that can be written to Android's install session. */
internal data class InstallPart(val member: String, val file: File, val receipt: CopyReceipt)

/** [receipt] describes the file the person opened. [parts] are the APKs taken from it. */
internal data class PackagePreview(val file: File, val packageName: String, val version: String,
    val minSdk: Int, val targetSdk: Int, val receipt: CopyReceipt, val label: String = packageName,
    val incomingVersionCode: Long? = null, val installedVersionCode: Long? = null,
    val installedVersionName: String? = null,
    val incomingPermissions: List<String>? = null, val installedPermissions: List<String>? = null,
    val nativeAbis: List<String>? = null,
    val parts: List<InstallPart> = listOf(InstallPart("base.apk", file, receipt)),
    val plan: PartPlan? = null, val stagedDir: File? = null,
    val signer: SignerReview = SignerReview(), val contents: PackageContents? = null,
    val icon: Bitmap? = null, val extraDataFiles: Int = 0, val partSigners: PartSignerReview? = null) {
    /** The parts that will be sent to Android, base first. */
    val chosen: List<InstallPart> get() = plan?.selected?.sortedBy { it.kind.ordinal }
        ?.mapNotNull { choice -> parts.firstOrNull { it.member == choice.member } } ?: parts
    val installSize: Long get() = chosen.sumOf { it.receipt.size }

    /** Delete only files this app staged. */
    fun discard() {
        file.delete()
        parts.forEach { it.file.delete() }
        stagedDir?.delete()
    }
}
internal data class ArchivePreview(val inventory: ArchiveInventory, val receipt: CopyReceipt, val problem: String? = null)
internal data class ImportPreview(val apk: PackagePreview? = null, val archive: ArchivePreview? = null)
internal data class ScreenState(val busy: Boolean = false, val preview: PackagePreview? = null,
    val message: String = "Choose an APK or package archive to inspect.", val pending: Boolean = false, val active: Boolean = false,
    val archive: ArchivePreview? = null, val subject: SubmissionSubject? = null,
    val problem: String? = null, val failure: FailureHelp? = null)

@Suppress("DEPRECATION")
internal fun numericVersion(info: PackageInfo): Long? =
    (if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong())
        .takeIf { it >= 0L }

internal object InstallController {
    internal const val PREPARING = "Preparing Android installation…"
    internal const val SUBMITTED = "Waiting for Android installation review…"
    internal const val SENT = "Confirmation sent to Android. Check session status if no result arrives."
    internal const val SUCCESS = "Android reported successful installation."
    internal const val SOURCE_REQUIRED = "Allow APK Installer as an installation source in Android settings, then explicitly select Install again."
    internal const val SOURCE_ALLOWED = "Installation source allowed. Select Install to continue. Signature trust has not been established."
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutable = MutableStateFlow(ScreenState())
    val state = mutable.asStateFlow()
    private var initialized = false
    @Volatile private var sentAt: Long? = null
    /** Time since the person continued to Android's own dialog, in this process. */
    fun sentAge(): Long? = sentAt?.let { SystemClock.elapsedRealtime() - it }
    /** Time since Android's last answer. Null when it was never recorded, negative when the clock went back. */
    fun resultAge(c: Context): Long? = prefs(c).getLong("status_time", 0L).takeIf { it > 0L }?.let { System.currentTimeMillis() - it }
    // Keep the ticket strongly referenced while this process lives. OS lookup after
    // process death is best-effort, not a guarantee that Android retained the token.
    private var heldConfirmation: PendingIntent? = null
    private fun prefs(c: Context) = c.getSharedPreferences("install_session", Context.MODE_PRIVATE)
    // Single local status record, never a package library or a trust assertion.
    private fun readSubject(p: SharedPreferences): SubmissionSubject? = runCatching {
        SubmissionSubject.from(p.getString("submitted_package", null), p.getString("submitted_label", null),
            p.getString("submitted_version", null), p.getLong("submitted_code", -1L))
    }.getOrNull()

    private fun SharedPreferences.Editor.withSubject(subject: SubmissionSubject?): SharedPreferences.Editor =
        remove("submitted_package").remove("submitted_label").remove("submitted_version").remove("submitted_code")
            .remove("submitted_record").remove("status_code").remove("status_detail").apply {
            if (subject != null) {
                putString("submitted_package", subject.packageName)
                putString("submitted_label", subject.label)
                putString("submitted_version", subject.version)
                subject.versionCode?.let { putLong("submitted_code", it) }
            }
        }
    private fun owned(c: Context): List<Int>? =
        runCatching { c.packageManager.packageInstaller.mySessions.map { it.sessionId } }.getOrNull()
    private fun ticket(c: Context): PendingIntent? {
        val p = prefs(c)
        val id = p.getInt("id", -1)
        val token = p.getString("token", null) ?: return null
        heldConfirmation = if (id >= 0 && p.getBoolean("awaiting_confirmation", false))
            ConfirmationTicket.find(c, id, token) else null
        return heldConfirmation
    }
    fun initialize(c: Context) {
        if (initialized) return
        initialized = true
        reconcile(c)
        // Fixed private cache only. Do not retain external URI permissions.
        File(c.cacheDir, "apk-stage").listFiles()?.forEach { left ->
            if (left.isDirectory && left.name.startsWith("split-analysis-"))
                left.listFiles()?.filter { it.isFile }?.forEach { it.delete() }
            left.delete()
        }
        InstallHistory.load(c)
        Widgets.follow(c)
    }
    private fun reconcile(c: Context) {
        val p = prefs(c)
        val id = p.getInt("id", -1)
        val saved = p.getString("status", null)
        val sessions = owned(c)
        if (sessions == null || sessions.isNotEmpty()) {
            val pending = id >= 0 && sessions?.contains(id) == true && ticket(c) != null
            mutable.value = ScreenState(active = true, pending = pending,
                subject = if (id >= 0 && sessions?.contains(id) == true) readSubject(p) else null,
                message = if (pending) "Android requires confirmation. Continue to the system dialog."
                    else "An earlier installation is unresolved. Check status or request cancellation; no automatic retry.")
        } else if (id >= 0) {
            mutable.value = ScreenState(message = "Earlier installation outcome unavailable. Check Android app settings.")
        } else if (saved != null) {
            val failed = saved.startsWith("Android reported installation failure or cancellation (status ")
            mutable.value = ScreenState(message = saved, subject = if (saved == SUCCESS || failed) readSubject(p) else null,
                failure = if (failed) explainFailure(p.getInt("status_code", 1), p.getString("status_detail", null)) else null)
        }
        else mutable.value = ScreenState()
    }
    fun import(c: Context, uri: Uri) {
        if (mutable.value.busy || mutable.value.active) return
        mutable.value.preview?.discard()
        mutable.value = ScreenState(busy = true, message = "Inspecting package…")
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { ApkInspector.inspect(c, uri) }
            }
            mutable.value = result.fold(
                onSuccess = {
                    if (it.archive != null) ScreenState(archive = it.archive, message = "Read-only archive inventory. Installation is not available for this format.")
                    else ScreenState(preview = it.apk, message = "Ready for Android installation review. Signature trust has not been established.")
                },
                onFailure = { ScreenState(message = "Cannot inspect this file.",
                    problem = (it as? IllegalArgumentException)?.message ?: "The file couldn't be read. It may be damaged.") }
            )
        }
    }
    // Return from Android Settings changes eligibility only. Never submit a session here.
    fun refreshInstallPermission(c: Context) {
        val prior = mutable.value
        if (prior.preview == null || prior.busy || prior.active || prior.pending) return
        val allowed = c.packageManager.canRequestPackageInstalls()
        if (allowed && prior.message == SOURCE_REQUIRED) {
            mutable.value = prior.copy(message = SOURCE_ALLOWED)
        } else if (!allowed && prior.message == SOURCE_ALLOWED) {
            mutable.value = prior.copy(message = SOURCE_REQUIRED)
        }
    }

    fun install(c: Context) {
        val prior = mutable.value
        val preview = prior.preview ?: return
        if (prior.busy || prior.active) return
        if (!c.packageManager.canRequestPackageInstalls()) {
            mutable.value = prior.copy(message = SOURCE_REQUIRED)
            return
        }
        val sessions = owned(c)
        if (sessions == null || sessions.isNotEmpty()) {
            preview.discard()
            reconcile(c)
            return
        }
        val subject = SubmissionSubject.from(preview.packageName, preview.label, preview.version, preview.incomingVersionCode)
        val record = HistoryEntry(System.currentTimeMillis(), preview.packageName, preview.label, preview.version,
            preview.incomingVersionCode ?: -1L, preview.installSize, preview.receipt.sha256,
            preview.signer.certificates.joinToString(","), preview.chosen.size, -1, "",
            preview.installedVersionName?.takeIf { it.isNotBlank() && preview.installedVersionCode != null }?.let { safePackageLabel(it, "Unknown") })
        ReviewedIcon.keep(preview.packageName, preview.icon)
        mutable.value = prior.copy(busy = true, message = PREPARING)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val installer = c.packageManager.packageInstaller
                    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                    params.setAppPackageName(preview.packageName)
                    val chosen = preview.chosen
                    check(chosen.isNotEmpty()) { "Nothing to install." }
                    params.setSize(chosen.sumOf { it.receipt.size })
                    params.setInstallReason(PackageManager.INSTALL_REASON_USER)
                    if (Build.VERSION.SDK_INT >= 33) params.setPackageSource(PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE)
                    if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
                    val id = installer.createSession(params)
                    val token = UUID.randomUUID().toString()
                    try {
                        // Persist identity before streaming; reconcile all owned sessions on restart,
                        // including the small gap between createSession and this durable write.
                        check(prefs(c).edit().putInt("id", id).putString("token", token)
                            .putBoolean("awaiting_confirmation", false)
                            .putString("status", "Preparing Android installation.").withSubject(subject)
                            .putString("submitted_record", encodeHistory(record)).commit())
                        installer.openSession(id).use { session ->
                            // Names inside the session are ours, never taken from the archive.
                            chosen.forEachIndexed { index, part ->
                                val name = if (index == 0) "base.apk" else "part-$index.apk"
                                val receipt = part.file.inputStream().use { input ->
                                    session.openWrite(name, 0, part.receipt.size).use { output ->
                                        val r = copyBounded(input, output)
                                        session.fsync(output)
                                        r
                                    }
                                }
                                require(receipt == part.receipt) { "Staged package changed." }
                            }
                            val callback = Intent(c, InstallResultReceiver::class.java)
                                .setAction("com.goreecloud.apkinstaller.INSTALL_RESULT")
                                .setData(Uri.parse("apkinstaller://session/$id/$token"))
                            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                            val pi = PendingIntent.getBroadcast(c, id, callback, flags)
                            session.commit(pi.intentSender)
                        }
                    } catch (e: Exception) {
                        // Do not clear identity or claim cancellation after an ambiguous commit.
                        runCatching { installer.abandonSession(id) }
                        throw e
                    } finally { preview.discard() }
                }
            }
            if (mutable.value.busy) {
                if (result.isSuccess) mutable.value = ScreenState(active = true, subject = subject, message = SUBMITTED)
                else {
                    preview.discard()
                    reconcile(c)
                    if (!mutable.value.active) mutable.value = ScreenState(message = "Installation submission failed or outcome unavailable. No automatic retry.")
                }
            }
        }
    }
    fun onResult(c: Context, intent: Intent) {
        initialize(c)
        if (intent.action != "com.goreecloud.apkinstaller.INSTALL_RESULT") return
        val p = prefs(c)
        val id = p.getInt("id", -1)
        val token = p.getString("token", null) ?: return
        if (id < 0 || intent.dataString != "apkinstaller://session/$id/$token" ||
            intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != id ||
            !intent.hasExtra(PackageInstaller.EXTRA_STATUS)) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val next = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            heldConfirmation = next?.let { runCatching { ConfirmationTicket.create(c, id, token, it) }.getOrNull() }
            val created = heldConfirmation != null
            val message = if (created) "Android requires confirmation. Continue to the system dialog." else "Android confirmation unavailable. No automatic retry."
            val persisted = p.edit().putBoolean("awaiting_confirmation", created).putString("status", message).commit()
            if (!persisted) {
                ConfirmationTicket.cancel(c, id, token)
                heldConfirmation = null
            }
            mutable.value = ScreenState(active = true, pending = created && persisted, subject = readSubject(p),
                message = if (persisted) message else "Cannot retain Android confirmation. Check status or request cancellation.")
        } else if (status < 0) {
            mutable.value = ScreenState(active = true, subject = readSubject(p), message = "Android reports an intermediate status ($status). Check session status.")
        } else {
            ConfirmationTicket.cancel(c, id, token)
            heldConfirmation = null
            val message = if (status == PackageInstaller.STATUS_SUCCESS) SUCCESS
                else "Android reported installation failure or cancellation (status $status)."
            // Android's text can quote the APK, so keep a short, cleaned copy only.
            val detail = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)?.let { safePackageLabel(it, "") }
            val record = p.getString("submitted_record", null)?.let(::decodeHistory)
            p.edit().remove("id").remove("token").remove("awaiting_confirmation").remove("submitted_record")
                .putString("status", message).putLong("status_time", System.currentTimeMillis()).putInt("status_code", status).putString("status_detail", detail).commit()
            mutable.value = ScreenState(message = message, subject = readSubject(p),
                failure = if (status == PackageInstaller.STATUS_SUCCESS) null else explainFailure(status, detail))
            if (record != null && AppSettings.keepHistory(c)) InstallHistory.add(c,
                record.copy(time = System.currentTimeMillis(), status = status, reason = failureReason(detail).orEmpty(),
                    previous = record.previous ?: "".takeIf { status == PackageInstaller.STATUS_SUCCESS && isFirstInstall(c, record.packageName) }))
        }
    }
    fun continueConfirmation(c: Context): Boolean {
        val sent = runCatching { ticket(c)?.send() ?: return false; true }.getOrDefault(false)
        if (sent) {
            heldConfirmation = null
            sentAt = SystemClock.elapsedRealtime()
            mutable.value = ScreenState(active = true, subject = readSubject(prefs(c)), message = SENT)
        }
        return sent
    }

    fun checkUnresolved(c: Context) {
        if (mutable.value.active && !mutable.value.busy) reconcile(c)
    }
    /** Explicit user request; only sessions owned by this application, never other installers. */
    fun requestCancellation(c: Context) {
        if (!mutable.value.active || mutable.value.busy) return
        val sessions = owned(c) ?: return
        val p = prefs(c)
        val id = p.getInt("id", -1)
        val token = p.getString("token", null)
        if (id >= 0 && token != null) ConfirmationTicket.cancel(c, id, token)
        heldConfirmation = null
        p.edit().putBoolean("awaiting_confirmation", false).apply()
        sessions.forEach { runCatching { c.packageManager.packageInstaller.abandonSession(it) } }
        reconcile(c)
        if (mutable.value.active) mutable.value = mutable.value.copy(message = "Cancellation requested. Android has not confirmed the outcome.")
    }
    /** Include or leave out an optional part of the reviewed app. */
    fun togglePart(member: String) {
        val now = mutable.value
        val preview = now.preview ?: return
        val plan = preview.plan ?: return
        if (now.busy || now.active) return
        runCatching { togglePart(plan, member) }.onSuccess { mutable.value = now.copy(preview = preview.copy(plan = it)) }
    }
    fun clear(c: Context) {
        val old = mutable.value
        if (old.busy || old.active) return
        old.preview?.discard()
        val p = prefs(c)
        val id = p.getInt("id", -1)
        val token = p.getString("token", null)
        if (id >= 0 && token != null) ConfirmationTicket.cancel(c, id, token)
        heldConfirmation = null
        p.edit().remove("status").remove("id").remove("token").remove("awaiting_confirmation").withSubject(null).apply()
        mutable.value = ScreenState()
    }
}
/** True only when Android shows this app and says it was never here before. A hidden app stays unknown. */
private fun isFirstInstall(c: Context, packageName: String): Boolean =
    runCatching { c.packageManager.getPackageInfo(packageName, 0).let { it.firstInstallTime == it.lastUpdateTime } }.getOrDefault(false)

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        InstallController.onResult(context.applicationContext, intent)
    }
}
