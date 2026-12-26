package com.goreecloud.apkinstaller

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Renders the real screens with invented apps, so the look can be reviewed. Emulator only. */
@RunWith(AndroidJUnit4::class)
class ScreenshotsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val hash = "3f9a1c7e5b2d8046a1f3c5e7092b4d6881aa2c4e6f80123456789abcdef01234"

    private fun icon(): Bitmap = Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(0xFFF2B441.toInt())
        p.color = 0xFF2B3A55.toInt(); c.drawCircle(108f, 128f, 58f, p)
        p.color = 0xFFFFF6E0.toInt(); c.drawCircle(108f, 100f, 46f, p)
    }
    private fun config(name: String) = SplitDescriptor("org.example.trailbook", 412, name, SplitRole.CONFIGURATION)
    private fun preview(stop: Boolean = false, wrongPart: Boolean = false): PackagePreview {
        val f = File("none"); val sizes = listOf(18_400_000L, 6_100_000L, 5_900_000L, 1_300_000L, 90_000L, 85_000L)
        val items = listOf("base.apk" to SplitDescriptor("org.example.trailbook", 412, null, SplitRole.BASE), "a" to config("config.x86_64"),
            "b" to config("config.arm64_v8a"), "c" to config("config.xxhdpi"), "d" to config("config.en"), "e" to config("config.de"))
        val old = listOf("android.permission.INTERNET", "android.permission.ACCESS_FINE_LOCATION")
        return PackagePreview(f, "org.example.trailbook", "4.1.2", 26, 35, CopyReceipt(31_875_000, hash), "Trailbook", 412,
            if (stop) 500 else 398, if (stop) "5.0.0" else "3.9.8", (old + listOf("android.permission.CAMERA", "android.permission.POST_NOTIFICATIONS", "android.permission.WAKE_LOCK")).sorted(),
            old, listOf("arm64-v8a", "x86_64"), items.mapIndexed { i, x -> InstallPart(x.first, f, CopyReceipt(sizes[i], hash)) },
            planParts(items, DeviceProfile(listOf("x86_64", "arm64-v8a"), 420, listOf("en"))), null,
            SignerReview(SignerStatus.CONFIRMED, listOf(hash.reversed()), "Example Trails", if (stop) SignerMatch.DIFFERENT else SignerMatch.SAME),
            PackageContents(14, 3, 4, 2, 5, debuggable = false, clearText = false), icon(),
            partSigners = PartSignerReview(wrongPart, items.drop(1).associate { (member, _) ->
                member to if (wrongPart && member == "a") PartSignature(PartSigner.OTHER, listOf(hash)) else PartSignature(PartSigner.SAME, listOf(hash.reversed())) }))
    }
    private val subject = requireNotNull(SubmissionSubject.from("org.example.trailbook", "Trailbook", "4.1.2", 412))
    private val history = listOf(
        HistoryEntry(1_798_100_000_000, "org.example.trailbook", "Trailbook", "4.1.2", 412, 25_890_000, hash, hash.reversed(), 4, 0, ""),
        HistoryEntry(1_798_010_000_000, "org.example.kettle", "Kettle Timer", "2.0", 20, 3_100_000, hash, hash, 1, 5, "INSTALL_FAILED_UPDATE_INCOMPATIBLE"),
        HistoryEntry(1_797_830_000_000, "org.example.paperplane", "Paperplane", "1.14", 114, 9_400_000, hash, hash, 1, 0, ""))

    // Compose nodes don't answer platform text search, so walk the live tree.
    private fun find(test: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        // Without this, a search right after a screen change can see the previous screen.
        if (Build.VERSION.SDK_INT >= 34) instrumentation.uiAutomation.clearCache()
        val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
        instrumentation.uiAutomation.rootInActiveWindow?.let(queue::add)
        var seen = 0
        while (queue.isNotEmpty() && seen++ < 2000) {
            val node = queue.removeFirst()
            if (test(node)) return node
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::add)
        }
        return null
    }
    // A row can be read out as one label, so its name is only the start of the text.
    private fun tap(text: String) {
        fun target() = find { it.isVisibleToUser && (it.text ?: it.contentDescription)?.startsWith(text) == true }
        var at = target()
        repeat(8) { if (at == null) { scroll(); at = target() } }
        while (at?.isClickable == false) at = at?.parent
        assertTrue("Tap $text", at?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
        SystemClock.sleep(900)
    }
    private fun outline(): String {
        val lines = mutableListOf<String>()
        find { n ->
            lines += listOf(n.className?.toString()?.substringAfterLast('.'), n.text?.take(40), n.contentDescription?.take(40),
                if (n.isClickable) "click" else "-", if (n.isVisibleToUser) "seen" else "hidden").joinToString("/")
            lines.size >= 60
        }
        return lines.joinToString(" ; ")
    }
    private fun scroll() { find { it.isScrollable }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD); SystemClock.sleep(700) }
    private fun shell(command: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }

    @Test fun renderEveryScreen() {
        assertEquals("true", InstrumentationRegistry.getArguments().getString("disposableEmulator"))
        assertTrue(Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish"))
        val dir = File(requireNotNull(context.getExternalFilesDir(null)), "screens").apply { deleteRecursively(); mkdirs() }
        val ready = SettingsState(welcomed = true)
        var count = 0
        var rowProblem: String? = null
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun shot(name: String, state: ScreenState = ScreenState(), dark: Boolean = false, tab: String = "open", settings: SettingsState = ready,
                     past: List<HistoryEntry> = history, around: Surroundings = Surroundings(canOpen = true), page: String? = null, wait: Long = 1500, before: () -> Unit = {}) {
                scenario.onActivity { it.setContent { androidx.compose.runtime.key(name) { InstallerTheme(dark) { InstallerApp(state, settings, past, around, Actions(), tab, page) } } } }
                SystemClock.sleep(wait); before(); instrumentation.waitForIdleSync()
                val image = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
                File(dir, "%02d-%s.png".format(++count, name)).outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            val review = ScreenState(preview = preview(), message = "Ready")
            shot("welcome", settings = SettingsState())
            shot("open-first", past = emptyList())
            shot("open"); shot("open-dark", dark = true)
            shot("inspecting", ScreenState(busy = true, message = "x"))
            shot("review", review); shot("review-dark", review, dark = true)
            shot("review-permissions", review) { tap("Permissions") }
            shot("review-parts", review) { tap("Parts"); scroll() }
            val wrongPart = ScreenState(preview = preview(wrongPart = true), message = "Ready")
            shot("review-wrong-part", wrongPart); shot("review-wrong-part-dark", wrongPart, dark = true)
            shot("review-wrong-part-list", wrongPart) { tap("Parts"); scroll() }
            shot("review-wrong-part-signature", wrongPart) { tap("Signature"); scroll() }
            shot("review-signature", review) { tap("Signature"); scroll() }
            shot("review-stop", ScreenState(preview = preview(true), message = "Ready"))
            shot("waiting", ScreenState(active = true, pending = true, subject = subject, message = "Android requires confirmation. Continue to the system dialog."))
            shot("success", ScreenState(message = InstallController.SUCCESS, subject = subject))
            shot("failure", ScreenState(message = "Android reported installation failure or cancellation (status 5).", subject = subject,
                failure = explainFailure(5, "INSTALL_FAILED_UPDATE_INCOMPATIBLE")))
            shot("apps", tab = "apps", wait = 4000)
            shot("history", tab = "history"); shot("history-dark", dark = true, tab = "history"); shot("history-empty", tab = "history", past = emptyList())
            shot("settings", tab = "settings"); shot("settings-dark", dark = true, tab = "settings")
            shot("review-fingerprint", review) { tap("File fingerprint"); scroll() }
            shot("problem", ScreenState(message = "x", problem = "This is only one part of an app. Open the complete download instead, which is often an APKS, XAPK or APKM file."))
            shot("app-detail", tab = "apps", page = context.packageName, wait = 4000)
            shot("report", tab = "settings", page = "report")
            shot("about", tab = "settings", page = "about")
            scenario.onActivity { it.setContent { InstallerTheme(false) { InstallerApp(ScreenState(), ready, history, Surroundings(), Actions(), "apps") } } }
            SystemClock.sleep(5000)
            rowProblem = runCatching { tap("APK Installer"); check(find { it.text?.toString() == "Save a copy" } != null) { "detail not shown" } }
                .exceptionOrNull()?.let { it.message + " | " + outline() }
            try {
                shell("settings put system font_scale 1.6"); SystemClock.sleep(2500)
                shot("review-large-text", review); shot("open-large-text")
            } finally { shell("settings put system font_scale 1.0"); SystemClock.sleep(2500) }
            try {
                shell("wm size 2560x1600"); shell("wm density 320"); SystemClock.sleep(4000)
                shot("tablet-open"); shot("tablet-review", review)
            } finally { shell("wm size reset"); shell("wm density reset"); SystemClock.sleep(2500) }
        }
        assertTrue("An app row must open from accessibility tools: " + rowProblem, rowProblem == null)
        assertEquals(33, dir.listFiles().orEmpty().size)
    }
}
