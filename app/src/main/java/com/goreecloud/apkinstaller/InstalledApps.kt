package com.goreecloud.apkinstaller

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import java.io.File
import java.io.OutputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Apps that have a launcher icon. Android hides the rest, and this app doesn't ask to see them. */
internal data class InstalledApp(
    val packageName: String, val label: String, val version: String, val versionCode: Long?,
    val files: List<File>, val updated: Long, val system: Boolean
) {
    val size: Long get() = files.sumOf { it.length() }
    val inParts: Boolean get() = files.size > 1
    val saveName: String get() {
        val name = label.map { if (it.isLetterOrDigit() || it in " .-_") it else ' ' }.joinToString("").trim().ifEmpty { packageName }
        return (name + " " + version.filter { it.isLetterOrDigit() || it in ".-_" }).trim().take(80) + if (inParts) ".apks" else ".apk"
    }
}

internal object InstalledApps {
    fun list(c: Context): List<InstalledApp> {
        val pm = c.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .mapNotNull { it.activityInfo?.packageName }.distinct().mapNotNull { name ->
                runCatching {
                    val info = pm.getPackageInfo(name, 0)
                    val app = info.applicationInfo ?: return@runCatching null
                    InstalledApp(name, safePackageLabel(app.loadLabel(pm), name), safePackageLabel(info.versionName, "Unknown"),
                        numericVersion(info), (listOf(app.publicSourceDir) + app.splitPublicSourceDirs.orEmpty()).map(::File),
                        info.lastUpdateTime, app.flags and ApplicationInfo.FLAG_SYSTEM != 0)
                }.getOrNull()
            }.sortedBy { it.label.lowercase() }
    }

    fun icon(c: Context, packageName: String, px: Int = 144): Bitmap? = runCatching {
        Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { bitmap ->
            c.packageManager.getApplicationIcon(packageName).apply { setBounds(0, 0, px, px) }.draw(Canvas(bitmap))
        }
    }.getOrNull()

    /**
     * Copy an app's APK files to the document the person created, then read them back.
     * Apps in several parts become one .apks file that this app can open again.
     * Only the app is saved, never its accounts or data.
     */
    fun save(c: Context, app: InstalledApp, target: Uri): Boolean {
        val resolver = c.contentResolver
        val saved = runCatching {
            require(app.files.isNotEmpty() && app.files.all { it.isFile && it.canRead() })
            val written = requireNotNull(resolver.openOutputStream(target, "wt")).use { raw -> digest(raw) { writeApp(app.files, it) } }
            val read = MessageDigest.getInstance("SHA-256")
            requireNotNull(resolver.openInputStream(target)).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) { val n = input.read(buffer); if (n < 0) break; read.update(buffer, 0, n) }
            }
            check(written.contentEquals(read.digest()))
        }.isSuccess
        // Never leave a half-written file that looks complete.
        if (!saved) runCatching { DocumentsContract.deleteDocument(resolver, target) }
        return saved
    }

    private fun digest(raw: OutputStream, write: (OutputStream) -> Unit): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        val out = DigestOutputStream(raw, digest)
        write(out)
        out.flush()
        return digest.digest()
    }
}

/** The icon from the last review, kept only in memory so the waiting and result screens can show it. */
internal object ReviewedIcon {
    private var owner: String? = null
    private var bitmap: Bitmap? = null
    fun keep(packageName: String, icon: Bitmap?) { owner = packageName; bitmap = icon }
    fun of(packageName: String): Bitmap? = bitmap.takeIf { owner == packageName }
}

/** Base first. Entry names are ours, so a hostile file name can't travel into the export. */
internal fun writeApp(files: List<File>, out: OutputStream) {
    if (files.size == 1) {
        files.single().inputStream().use { it.copyTo(out) }
        return
    }
    val zip = ZipOutputStream(out)
    zip.setLevel(0)
    files.forEachIndexed { index, file ->
        zip.putNextEntry(ZipEntry(if (index == 0) "base.apk" else "part-$index.apk"))
        file.inputStream().use { it.copyTo(zip) }
        zip.closeEntry()
    }
    zip.finish()
}

internal fun formatDate(time: Long): String =
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(time))

internal val deviceName: String get() = Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL
