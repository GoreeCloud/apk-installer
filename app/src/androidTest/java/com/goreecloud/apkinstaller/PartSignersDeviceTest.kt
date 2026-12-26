package com.goreecloud.apkinstaller

import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Runs the app's own check on this Android version. Reads invented sets and installs nothing. */
class PartSignersDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun read(name: String): PackagePreview {
        val file = File(File(context.cacheDir, "test-import").apply { mkdirs() }, "signers.apks")
        try {
            val source = instrumentation.uiAutomation.executeShellCommand("cat /data/local/tmp/gc-apk-set-$name.apks")
            ParcelFileDescriptor.AutoCloseInputStream(source).use { input -> file.outputStream().use { copyBounded(input, it, 2L * 1024 * 1024) } }
            val preview = ApkInspector.inspect(context, FileProvider.getUriForFile(context, context.packageName + ".test-fixture", file))
            return requireNotNull(preview.apk) { preview.archive?.problem ?: "no app" }
        } finally { file.delete() }
    }

    private fun check(name: String, vararg expected: Pair<String, PartSigner>, more: (PackagePreview) -> Unit = {}) {
        val p = read(name)
        try {
            val review = requireNotNull(p.partSigners) { name }
            val signers = p.plan!!.parts.filter { it.kind != PartKind.BASE }.associate { it.descriptor.splitName to review.of(it.member) }
            // Android 8 to 10 and 15 give no usable answer. Saying "same signer" there would be a guess.
            val known = Build.VERSION.SDK_INT >= 30 && Build.VERSION.SDK_INT != 35
            assertEquals(name, if (known) expected.toMap() else expected.associate { it.first to PartSigner.UNKNOWN }, signers)
            assertEquals(name, known && expected.any { it.second.wrong }, review.refused)
            if (known) more(p) else assertEquals(FindingLevel.NOTE, partSignerFinding(review, p.plan)!!.level)
            assertTrue("Links removed: $name", File(context.cacheDir, "apk-stage").listFiles().orEmpty().none { it.name.startsWith("signers-") })
            assertTrue("Staged files kept: $name", p.parts.all { it.file.length() == it.receipt.size })
        } finally { p.discard() }
    }

    @Test fun everyPartIsComparedOnThisAndroidVersion() {
        assertEquals("true", InstrumentationRegistry.getArguments().getString("disposableEmulator"))
        assertTrue("Disposable emulator only", Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish"))
        val named = Build.VERSION.SDK_INT >= 36
        check("complete", "config.x86_64" to PartSigner.SAME, "config.arm64_v8a" to PartSigner.SAME, "config.en" to PartSigner.SAME) { p ->
            assertNull(partSignerFinding(p.partSigners, p.plan))
            if (named) assertTrue(p.partSigners!!.parts.values.all { it.certificates == p.signer.certificates })
        }
        check("rotated", "config.x86_64" to PartSigner.SAME)
        check("mixed", "config.x86_64" to if (named) PartSigner.OTHER else PartSigner.MISMATCH) { p ->
            assertEquals(FindingLevel.STOP, partSignerFinding(p.partSigners, p.plan)!!.level)
            if (named) assertNotEquals(p.signer.certificates, p.partSigners!!.parts.values.single().certificates)
        }
        check("altered", "config.x86_64" to if (named) PartSigner.BROKEN else PartSigner.MISMATCH, "config.en" to PartSigner.SAME)
        assertNull("Nothing to compare with a broken main part", read("damaged").also { it.discard() }.partSigners)
    }
}
