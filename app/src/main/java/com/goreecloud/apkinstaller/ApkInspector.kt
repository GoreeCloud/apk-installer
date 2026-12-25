package com.goreecloud.apkinstaller

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.util.TypedValue
import java.io.File
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import org.xmlpull.v1.XmlPullParser

/** Copies a chosen file into private storage and reads it there. Never installs anything. */
internal object ApkInspector {
    @Suppress("DEPRECATION")
    private val signingFlags = if (Build.VERSION.SDK_INT >= 28)
        PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES else PackageManager.GET_SIGNATURES
    @Suppress("DEPRECATION")
    private const val CONTENT_FLAGS = PackageManager.GET_PERMISSIONS or PackageManager.GET_ACTIVITIES or
        PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS

    fun inspect(c: Context, uri: Uri): ImportPreview {
        require(uri.scheme == "content") { "Choose a file with Android's file picker." }
        val dir = File(c.cacheDir, "apk-stage").apply { mkdirs() }
        val file = File.createTempFile("import-", ".apk", dir)
        try {
            val receipt = c.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { copyBounded(input, it) }
            } ?: throw IllegalArgumentException("The file couldn't be opened.")
            val inventory = try { inspectArchive(file) } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException("This isn't an app file, or it's damaged.")
            }
            return when (inventory.kind) {
                ArchiveKind.APK -> ImportPreview(apk = inspectSingle(c, file, receipt, inventory))
                ArchiveKind.BUNDLETOOL, ArchiveKind.XAPK, ArchiveKind.APKM, ArchiveKind.COLLECTION -> try {
                    ImportPreview(apk = inspectSet(c, file, dir, receipt))
                } catch (e: Exception) {
                    file.delete()
                    ImportPreview(archive = ArchivePreview(inventory, receipt,
                        (e as? SetProblem)?.message ?: "One of the apps inside this file couldn't be read. It may be damaged."))
                }
                else -> {
                    file.delete()
                    ImportPreview(archive = ArchivePreview(inventory, receipt, when (inventory.kind) {
                        ArchiveKind.AAB -> "This is an app bundle for publishing. Android can't install it directly."
                        else -> "There's no app in this file."
                    }))
                }
            }
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }

    private fun inspectSingle(c: Context, file: File, receipt: CopyReceipt, inventory: ArchiveInventory): PackagePreview {
        validateApkStructure(file)
        val descriptor = runCatching { readSplitManifest(file) }.getOrNull()
        require(descriptor?.splitName == null) {
            "This is only one part of an app. Open the complete download instead, which is often an APKS, XAPK or APKM file."
        }
        val plan = descriptor?.takeIf { it.splitsRequired || it.requiredSplitTypes.isNotEmpty() }?.let {
            PartPlan(listOf(PartChoice("base.apk", it, PartKind.BASE, locked = true)), missingParts(listOf(it)))
        }
        return describe(c, file, receipt, inventory.nativeAbis).copy(plan = plan)
    }

    private fun inspectSet(c: Context, archive: File, dir: File, receipt: CopyReceipt): PackagePreview {
        val extraData = java.util.zip.ZipFile(archive).use { zip ->
            zip.entries().asSequence().count { it.name.endsWith(".obb", ignoreCase = true) }
        }
        val staged = stageSplitCandidates(archive, dir)
        try {
            val described = staged.candidates.map { it.member to readSplitManifest(it.file) }
            val plan = planParts(described, device(c))
            val base = staged.candidates.first { it.member == plan.parts.single { p -> p.kind == PartKind.BASE }.member }
            val abis = plan.parts.filter { it.kind == PartKind.PROCESSOR }.mapNotNull { it.value }.distinct()
            val native = abis.ifEmpty { inspectArchive(base.file).nativeAbis }
            // Reading is done, so the copy of the outer file is no longer needed.
            archive.delete()
            val parts = staged.candidates.map { InstallPart(it.member, it.file, it.receipt) }
            return describe(c, base.file, receipt, native).copy(parts = parts, plan = plan,
                stagedDir = base.file.parentFile, extraDataFiles = extraData)
        } catch (e: Exception) {
            runCatching { staged.close() }
            throw e
        }
    }

    private fun device(c: Context): DeviceProfile {
        val config = c.resources.configuration
        val locales = config.locales
        return DeviceProfile(Build.SUPPORTED_ABIS.toList(), config.densityDpi,
            (0 until locales.size()).map { locales[it].language })
    }

    private fun describe(c: Context, base: File, receipt: CopyReceipt, abis: List<String>?): PackagePreview {
        val pm = c.packageManager
        val info = pm.getPackageArchiveInfo(base.absolutePath, CONTENT_FLAGS)
            ?: throw SetProblem("Android couldn't read this app. The file may be damaged.")
        val app = info.applicationInfo ?: throw SetProblem("Android couldn't read this app.")
        if (app.minSdkVersion > Build.VERSION.SDK_INT) throw SetProblem(
            "This app needs " + androidVersion(app.minSdkVersion) + " or later. This device has " + androidVersion(Build.VERSION.SDK_INT) + ".")
        // Read the name and icon from the private copy. Neither one identifies the publisher.
        app.sourceDir = base.absolutePath
        app.publicSourceDir = base.absolutePath
        val label = safePackageLabel(runCatching { app.loadLabel(pm) }.getOrNull(), info.packageName)
        // Android may hide installed apps. A failed lookup means unknown, never absent.
        val installed = runCatching { pm.getPackageInfo(info.packageName, PackageManager.GET_PERMISSIONS or signingFlags) }.getOrNull()
        return PackagePreview(base, info.packageName, safePackageLabel(info.versionName, "Unknown"),
            app.minSdkVersion, app.targetSdkVersion, receipt, label,
            numericVersion(info), installed?.let(::numericVersion),
            installed?.let { safePackageLabel(it.versionName, "Unknown") },
            permissionNames(info.requestedPermissions),
            installed?.let { permissionNames(it.requestedPermissions) }, abis,
            signer = signer(pm, base, installed), contents = contents(info, app), icon = boundedIcon(pm, app))
    }

    private fun contents(info: PackageInfo, app: ApplicationInfo): PackageContents {
        val components = listOf(info.activities, info.services, info.receivers, info.providers).map { it.orEmpty().toList() }
        return PackageContents(components[0].size, components[1].size, components[2].size, components[3].size,
            components.sumOf { list -> list.count { it.exported } },
            app.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
            app.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC != 0)
    }

    private fun Array<out android.content.pm.ComponentInfo>?.orEmpty(): Array<out android.content.pm.ComponentInfo> = this ?: emptyArray()

    /**
     * Asking for signer details makes Android verify the staged file. When the plain
     * read worked and this one fails, Android did not accept the signature.
     */
    private fun signer(pm: PackageManager, file: File, installed: PackageInfo?): SignerReview {
        val signed = runCatching { pm.getPackageArchiveInfo(file.absolutePath, signingFlags) }.getOrNull()
            ?: return SignerReview(SignerStatus.REFUSED)
        val current = currentSigners(signed)
        if (current.isEmpty()) return SignerReview(SignerStatus.UNAVAILABLE)
        val prints = current.map(::fingerprint).sorted()
        val existing = installed?.let(::currentSigners).orEmpty().map(::fingerprint).sorted()
        val match = when {
            existing.isEmpty() -> SignerMatch.UNKNOWN
            existing == prints -> SignerMatch.SAME
            existing.size == 1 && existing.single() in signerHistory(signed) -> SignerMatch.ROTATED
            else -> SignerMatch.DIFFERENT
        }
        val names = names(current.first())
        return SignerReview(SignerStatus.CONFIRMED, prints,
            (names["O"] ?: names["CN"])?.let { safePackageLabel(it, "").ifBlank { null } }, match,
            names["CN"].equals("Android Debug", ignoreCase = true))
    }

    @Suppress("DEPRECATION")
    private fun currentSigners(info: PackageInfo): List<Signature> =
        (if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners?.toList() else null)
            ?.takeIf { it.isNotEmpty() } ?: info.signatures?.toList().orEmpty()

    private fun signerHistory(info: PackageInfo): Set<String> =
        if (Build.VERSION.SDK_INT < 28 || info.signingInfo?.hasMultipleSigners() != false) emptySet()
        else info.signingInfo?.signingCertificateHistory.orEmptySignatures().map(::fingerprint).toSet()

    private fun Array<out Signature>?.orEmptySignatures(): List<Signature> = this?.toList() ?: emptyList()

    private fun fingerprint(signature: Signature): String =
        MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }

    /** Names a signer wrote into their own certificate. Nobody has checked them. */
    private fun names(signature: Signature): Map<String, String> = runCatching {
        val cert = CertificateFactory.getInstance("X.509")
            .generateCertificate(signature.toByteArray().inputStream()) as X509Certificate
        Regex("(CN|O)=((?:\\\\.|[^,\\\\])+)").findAll(cert.subjectX500Principal.name.take(1024))
            .associate { it.groupValues[1] to it.groupValues[2].replace("\\", "") }
    }.getOrDefault(emptyMap())

    /** Draw the app's icon only after checking that every image in it has a sensible size. */
    private fun boundedIcon(pm: PackageManager, app: ApplicationInfo, px: Int = 216): Bitmap? = try {
        val res = pm.getResourcesForApplication(app)
        if (app.icon == 0 || !boundedDrawable(res, app.icon, 0)) null
        else Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { bitmap ->
            @Suppress("DEPRECATION")
            res.getDrawable(app.icon, null).apply { setBounds(0, 0, px, px) }.draw(Canvas(bitmap))
        }
    } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null } catch (e: StackOverflowError) { null }

    private fun boundedDrawable(res: Resources, id: Int, depth: Int): Boolean {
        if (depth > 3) return false
        val value = TypedValue().also { res.getValue(id, it, true) }
        if (value.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT) return true
        val path = value.string?.toString() ?: return false
        if (!path.endsWith(".xml")) {
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            res.openRawResource(id).use { BitmapFactory.decodeStream(it, null, size) }
            return size.outWidth in 1..1024 && size.outHeight in 1..1024
        }
        res.getXml(id).use { xml ->
            var events = 0
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (++events > 2000) return false
                if (xml.eventType != XmlPullParser.START_TAG) continue
                if (xml.name.startsWith("animated") || xml.name == "nine-patch") return false
                for (i in 0 until xml.attributeCount) {
                    val name = xml.getAttributeName(i)
                    if (name != "drawable" && name != "src") continue
                    val target = xml.getAttributeResourceValue(i, 0)
                    if (target == 0 || !boundedDrawable(res, target, depth + 1)) return false
                }
            }
        }
        return true
    }
}

internal fun androidVersion(api: Int): String = when (api) {
    in 1..20 -> "Android 4"
    21 -> "Android 5"; 22 -> "Android 5.1"; 23 -> "Android 6"; 24 -> "Android 7"; 25 -> "Android 7.1"
    26 -> "Android 8"; 27 -> "Android 8.1"; 28 -> "Android 9"; 29 -> "Android 10"; 30 -> "Android 11"
    31 -> "Android 12"; 32 -> "Android 12L"; else -> "Android " + (api - 20)
}

internal fun findingsFor(p: PackagePreview, sdk: Int = Build.VERSION.SDK_INT,
                         abis: List<String> = Build.SUPPORTED_ABIS.toList()): List<Finding> = reviewFindings(FindingInput(
    sdk, p.targetSdk, comparePackageVersions(p.incomingVersionCode, p.installedVersionCode), p.signer,
    compareDeviceAbis(p.nativeAbis, abis), p.incomingPermissions,
    comparePermissionRequests(p.incomingPermissions, p.installedPermissions), p.contents,
    p.plan?.missing.orEmpty(), p.extraDataFiles))
