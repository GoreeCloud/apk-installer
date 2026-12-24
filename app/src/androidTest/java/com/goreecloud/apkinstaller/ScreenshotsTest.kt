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
    private fun preview(stop: Boolean = false): PackagePreview {
        val f = File("none"); val sizes = listOf(18_400_000L, 6_100_000L, 5_900_000L, 1_300_000L, 90_000L, 85_000L)
        val items = listOf("base.apk" to SplitDescriptor("org.example.trailbook", 412, null, SplitRole.BASE), "a" to config("config.x86_64"),
            "b" to config("config.arm64_v8a"), "c" to config("config.xxhdpi"), "d" to config("config.en"), "e" to config("config.de"))
        val old = listOf("android.permission.INTERNET", "android.permission.ACCESS_FINE_LOCATION")
        return PackagePreview(f, "org.example.trailbook", "4.1.2", 26, 35, CopyReceipt(31_875_000, hash), "Trailbook", 412,
            if (stop) 500 else 398, if (stop) "5.0.0" else "3.9.8", (old + listOf("android.permission.CAMERA", "android.permission.POST_NOTIFICATIONS", "android.permission.WAKE_LOCK")).sorted(),
            old, listOf("arm64-v8a", "x86_64"), items.mapIndexed { i, x -> InstallPart(x.first, f, CopyReceipt(sizes[i], hash)) },
            planParts(items, DeviceProfile(listOf("x86_64", "arm64-v8a"), 420, listOf("en"))), null,
            SignerReview(SignerStatus.CONFIRMED, listOf(hash.reversed()), "Example Trails", if (stop) SignerMatch.DIFFERENT else SignerMatch.SAME),
            PackageContents(14, 3, 4, 2, 5, debuggable = false, clearText = false), icon())
    }
    private val subject = requireNotNull(SubmissionSubject.from("org.example.trailbook", "Trailbook", "4.1.2", 412))
    private val history = listOf(
        HistoryEntry(1_766_570_000_000, "org.example.trailbook", "Trailbook", "4.1.2", 412, 25_890_000, hash, hash.reversed(), 4, 0, ""),
        HistoryEntry(1_766_480_000_000, "org.example.kettle", "Kettle Timer", "2.0", 20, 3_100_000, hash, hash, 1, 5, "INSTALL_FAILED_UPDATE_INCOMPATIBLE"),
        HistoryEntry(1_766_300_000_000, "org.example.paperplane", "Paperplane", "1.14", 114, 9_400_000, hash, hash, 1, 0, ""))

    private fun tap(text: String): Boolean {
        val node = instrumentation.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(text)?.firstOrNull { it.isVisibleToUser } ?: return false
        var at: AccessibilityNodeInfo? = node
        while (at != null) { if (at.isClickable) return at.performAction(AccessibilityNodeInfo.ACTION_CLICK); at = at.parent }
        return false
    }

    @Test fun renderEveryScreen() {
        assertEquals("true", InstrumentationRegistry.getArguments().getString("disposableEmulator"))
        assertTrue(Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish"))
        val dir = File(requireNotNull(context.getExternalFilesDir(null)), "screens").apply { deleteRecursively(); mkdirs() }
        val ready = SettingsState(welcomed = true)
        var count = 0
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun shot(name: String, state: ScreenState = ScreenState(), dark: Boolean = false, tab: String = "open", settings: SettingsState = ready,
                     past: List<HistoryEntry> = history, around: Surroundings = Surroundings(canOpen = true), wait: Long = 1500, before: () -> Unit = {}) {
                scenario.onActivity { it.setContent { androidx.compose.runtime.key(name) { InstallerTheme(dark) { InstallerApp(state, settings, past, around, Actions(), tab) } } } }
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
            shot("review-permissions", review) { tap("Permissions"); SystemClock.sleep(900) }
            shot("review-parts", review) { tap("Parts"); SystemClock.sleep(900) }
            shot("review-stop", ScreenState(preview = preview(true), message = "Ready"))
            shot("waiting", ScreenState(active = true, pending = true, subject = subject, message = "Android requires confirmation. Continue to the system dialog."))
            shot("success", ScreenState(message = InstallController.SUCCESS, subject = subject))
            shot("failure", ScreenState(message = "Android reported installation failure or cancellation (status 5).", subject = subject,
                failure = explainFailure(5, "INSTALL_FAILED_UPDATE_INCOMPATIBLE")))
            shot("apps", tab = "apps", wait = 4000)
            shot("history", tab = "history"); shot("history-dark", dark = true, tab = "history"); shot("history-empty", tab = "history", past = emptyList())
            shot("settings", tab = "settings"); shot("settings-dark", dark = true, tab = "settings")
            shot("about", tab = "settings") { repeat(4) { scrollDown() }; tap("About APK Installer"); SystemClock.sleep(900) }
        }
        assertEquals(20, dir.listFiles().orEmpty().size)
    }

    private fun scrollDown() {
        fun find(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (n == null) return null
            if (n.isScrollable) return n
            for (i in 0 until n.childCount) find(n.getChild(i))?.let { return it }
            return null
        }
        find(instrumentation.uiAutomation.rootInActiveWindow)?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
        SystemClock.sleep(500)
    }
}
