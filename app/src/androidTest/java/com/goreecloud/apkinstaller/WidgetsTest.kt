package com.goreecloud.apkinstaller

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.activity.compose.setContent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.FutureTask
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The widgets as Android draws them, to compare with the approved drawings, and as a home screen uses them. Emulator only. */
@RunWith(AndroidJUnit4::class)
class WidgetsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val problems = mutableListOf<String>()

    @Before fun onlyOnDisposableEmulators() {
        assertEquals("true", InstrumentationRegistry.getArguments().getString("disposableEmulator"))
        assertTrue(Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish"))
    }

    private fun shell(command: String) = ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
    private fun <T> main(block: () -> T): T { val task = FutureTask { block() }; instrumentation.runOnMainSync(task); return task.get() }
    private fun checkpoint(label: String) = instrumentation.sendStatus(2, Bundle().apply { putString("stream", "\nGC_APK_CHECKPOINT: $label\n") })
    private fun await(label: String, condition: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 30_000
        while (!condition()) { if (SystemClock.elapsedRealtime() > end) fail("Timed out: $label; screen shows " + front()); SystemClock.sleep(200) }
        checkpoint(label)
    }
    private fun front() = instrumentation.uiAutomation.rootInActiveWindow?.packageName?.toString()

    // ---- pictures

    private class Item(val room: WidgetRoom, val picture: (WidgetFaces) -> RemoteViews)
    private val wide = WidgetRoom(344, 160)
    private val small = WidgetRoom(160, 160)
    private val slim = WidgetRoom(344, 72)
    /** Measured on a real phone with five columns: four of them, and two. */
    private val narrow = WidgetRoom(265, 151)
    private val tiny = WidgetRoom(129, 151)
    private val subject = SubmissionSubject.from("org.example.fern", "Fern Notes", "4.2", 42)
    private val waiting = ScreenState(active = true, pending = true, subject = subject)
    private val working = ScreenState(active = true, subject = subject, message = InstallController.SUBMITTED)
    private val stuck = ScreenState(active = true, subject = subject, message = "x")
    private val done = ScreenState(subject = subject, message = InstallController.SUCCESS)
    private val stopped = ScreenState(subject = subject, message = "x", failure = explainFailure(5, null))

    private fun wait(state: ScreenState, room: WidgetRoom, names: Boolean = true) = Item(room) { it.message(waitingFace(state, names, 0, 0, true), room) { null } }
    private fun face(room: WidgetRoom, keeping: Boolean, broken: Boolean) = Item(room) { it.message(requireNotNull(historyFace(emptyList(), keeping, broken)), room) { null } }
    private fun icon(name: String): Bitmap? = if (name == "org.example.kiln") null else Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888).apply {
        eraseColor(Color.parseColor(when (name) { "org.example.fern" -> "#2F6B4F"; "org.example.tidewater" -> "#143F63"; else -> "#E9573F" }))
    }
    private fun list(room: WidgetRoom, names: Boolean = true, from: Int = 0) = Item(room) { it.list(widgetLines(context, exampleHistory().drop(from), names), room, ::icon) { null } }
    private val loading = Item(wide) { RemoteViews(context.packageName, R.layout.widget_loading) }

    private fun texts(view: View): List<TextView> = when (view) {
        is TextView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun sheet(scenario: ActivityScenario<MainActivity>, dir: File, name: String, dark: Boolean, scale: Float, rows: List<List<Item>>) {
        val title = name + if (dark) "-dark" else ""
        lateinit var board: ViewGroup
        scenario.onActivity { activity ->
            val shown = activity.createConfigurationContext(Configuration(activity.resources.configuration).apply {
                fontScale = scale
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            })
            fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()
            board = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(Color.parseColor(if (dark) "#0B0E0C" else "#D9E0D9")) }
            for (row in rows) {
                val line = LinearLayout(activity).apply { gravity = Gravity.CENTER }
                for (item in row) FrameLayout(activity).let { place ->
                    place.addView(item.picture(WidgetFaces(shown)).apply(shown, place))
                    line.addView(place, LinearLayout.LayoutParams(dp(item.room.width), dp(item.room.height)).apply { setMargins(dp(6), dp(6), dp(6), dp(6)) })
                }
                board.addView(line)
            }
            activity.setContentView(board)
        }
        instrumentation.waitForIdleSync()
        SystemClock.sleep(900)
        shot(dir, title)
        main {
            for (view in texts(board).filter { it.isShown && it.text.isNotEmpty() }) {
                val layout = view.layout ?: continue
                if ((0 until layout.lineCount).any { layout.getEllipsisCount(it) > 0 } || layout.lineCount > 1 || layout.height > view.height + 3) problems += "$title: \"${view.text}\" in ${view.width}x${view.height}"
            }
        }
    }
    private fun shot(dir: File, name: String) {
        val image = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun everyWidgetInEveryState() {
        val dir = File(requireNotNull(context.getExternalFilesDir(null)), "widgets").apply { deleteRecursively(); mkdirs() }
        val sheets = listOf(
            "waiting-1" to listOf(listOf(wait(waiting, wide)), listOf(wait(working, wide)), listOf(wait(done, wide)), listOf(wait(stopped, wide))),
            "waiting-2" to listOf(listOf(wait(ScreenState(), wide)), listOf(loading), listOf(wait(stuck, wide)), listOf(wait(waiting, wide, false))),
            "waiting-3" to listOf(listOf(wait(waiting, small), wait(ScreenState(), small)), listOf(wait(done, small), wait(stopped, small)), listOf(wait(working, small), wait(stuck, small)), listOf(wait(waiting, small, false), wait(stopped, small, false))),
            "waiting-4" to listOf(waiting, working, done, stopped, ScreenState(), stuck).map { listOf(wait(it, slim)) } + listOf(listOf(wait(waiting, slim, false))) + listOf(listOf(wait(done, slim, false))),
            "waiting-5" to listOf(listOf(wait(waiting, narrow)), listOf(wait(ScreenState(), narrow)), listOf(wait(stopped, narrow, false)), listOf(wait(waiting, tiny), wait(ScreenState(), tiny))),
            "last-1" to listOf(listOf(list(WidgetRoom(344, 276))), listOf(list(WidgetRoom(344, 150))), listOf(list(small), list(small, from = 2))),
            "last-2" to listOf(listOf(face(wide, true, false)), listOf(face(wide, false, false)), listOf(face(wide, true, true)), listOf(face(small, false, false), face(small, true, false))),
            "last-3" to listOf(listOf(list(WidgetRoom(344, 214), names = false)), listOf(list(small, names = false), list(small, names = false, from = 2)), listOf(list(narrow)), listOf(list(tiny), list(tiny, from = 3))),
            "last-4" to listOf(listOf(list(narrow, from = 2)), listOf(list(narrow, names = false, from = 1)), listOf(face(narrow, false, false)), listOf(face(narrow, true, true))))
        val large = WidgetRoom(344, 188)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            for ((name, rows) in sheets) for (dark in listOf(false, true)) sheet(scenario, dir, name, dark, 1f, rows)
            for (dark in listOf(false, true)) sheet(scenario, dir, "large-text", dark, 2f, listOf(listOf(wait(waiting, large)), listOf(list(large, from = 0)), listOf(wait(stopped, slim)), listOf(wait(ScreenState(), small), list(small))))
            for ((name, last, names, dark) in listOf(listOf("setup-waiting", false, false, false), listOf("setup-last", true, true, false), listOf("setup-last-dark", true, false, true))) {
                scenario.onActivity { it.setContent { InstallerTheme(dark as Boolean) { WidgetQuestion(last as Boolean, names as Boolean, true, {}) {} } } }
                SystemClock.sleep(1500)
                shot(dir, name as String)
            }
        }
        assertEquals("Text that does not fit", emptyList<String>(), problems)
        assertEquals(23, dir.listFiles().orEmpty().size)
        checkpoint("Every widget drawn in light and dark, and no text is cut off")
    }

    // ---- on a home screen

    @Test fun widgetsWorkOnAHomeScreen() {
        shell("appwidget grantbind --package " + context.packageName + " --user 0")
        val manager = AppWidgetManager.getInstance(context)
        val host = main { AppWidgetHost(context, 77) }
        // Not an ActivityScenario: the widgets open the app from outside, which that helper does not follow.
        val activity = instrumentation.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        run {
            main { InstallController.clear(context); InstallHistory.clear(context); AppSettings.update(context) { s -> s.copy(welcomed = true, history = false) } }
            fun place(kind: Class<*>): Pair<Int, AppWidgetHostView> = main {
                val id = host.allocateAppWidgetId()
                assertTrue("Bound", manager.bindAppWidgetIdIfAllowed(id, ComponentName(context, kind), Bundle().apply {
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 344); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 344)
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 160); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160)
                }))
                id to host.createView(context, id, manager.getAppWidgetInfo(id))
            }
            fun AppWidgetHostView.says(text: String) = main { texts(this).any { it.visibility == View.VISIBLE && it.text.toString() == text } }
            try {
                main { host.startListening() }
                val (_, wait) = place(WaitingInstallWidget::class.java)
                val (id, last) = place(LastInstallsWidget::class.java)
                await("Waiting widget at rest") { wait.says("Nothing is waiting") }
                await("Last installs says that history is off") { last.says("History is off") }
                main { assertTrue(last.findViewById<View>(R.id.widget_button).performClick()) }
                await("One tap turned history on") { AppSettings.state.value.history && last.says("No installs yet") }

                val entry = HistoryEntry(System.currentTimeMillis(), context.packageName, "Fern Notes", "4.2", 1, 1, "", "", 1, 0, "", "4.1")
                InstallHistory.add(context, entry)
                await("A new install appears without its name") { last.says("Installed") && last.says("An update") && !last.says("Fern Notes") }
                WidgetNames.allow(context, id, true)
                main { LastInstallsWidget().onUpdate(context, manager, intArrayOf(id)) }
                await("Its name appears once allowed") { last.says("Fern Notes") && last.says("4.1 to 4.2") }
                main { assertTrue(last.findViewById<View>(R.id.widget_row).performClick()) }
                await("A tap opens its details") { find("Remove from history") }

                main { assertTrue(wait.findViewById<View>(R.id.widget_button).performClick()) }
                await("Choose package opens the file picker") { front()?.contains("documentsui") == true }
                shell("input keyevent KEYCODE_BACK")
                await("Back in the app") { front() == context.packageName }
                main { host.deleteAppWidgetId(id) }
                await("A removed widget forgets its choice") { !WidgetNames.chosen(context, id) }
            } finally {
                main { host.stopListening(); host.deleteHost() }
                InstallHistory.clear(context)
                main { activity.finishAndRemoveTask() }
            }
        }
        checkpoint("Widgets work on a home screen")
    }

    private fun find(text: String): Boolean {
        if (Build.VERSION.SDK_INT >= 34) instrumentation.uiAutomation.clearCache()
        val queue = java.util.ArrayDeque(listOfNotNull(instrumentation.uiAutomation.rootInActiveWindow))
        var seen = 0
        while (queue.isNotEmpty() && seen++ < 2000) {
            val node = queue.removeFirst()
            if (node.text?.toString() == text) return true
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::add)
        }
        return false
    }
}
