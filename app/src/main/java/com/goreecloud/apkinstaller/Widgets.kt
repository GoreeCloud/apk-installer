package com.goreecloud.apkinstaller

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.util.TypedValue
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** Remembers for each widget whether it may show app names. Not until the person allows it. */
internal object WidgetNames {
    private fun prefs(c: Context) = c.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    fun allowed(c: Context, widget: Int) = prefs(c).getBoolean("names.$widget", false)
    fun chosen(c: Context, widget: Int) = prefs(c).contains("names.$widget")
    fun allow(c: Context, widget: Int, names: Boolean) = prefs(c).edit().putBoolean("names.$widget", names).apply()
    fun remove(c: Context, widgets: IntArray) = prefs(c).edit().apply { widgets.forEach { remove("names.$it") } }.apply()
    /** Android can give a restored widget a new number. */
    fun rename(c: Context, old: IntArray, new: IntArray) = prefs(c).edit().apply {
        val allowed = old.map { allowed(c, it) }
        old.forEach { remove("names.$it") }
        new.zip(allowed).forEach { (widget, names) -> putBoolean("names.$widget", names) }
    }.apply()
}

/** What a tap on a widget asks of the app. It stays in memory, so no other app can hand one in. */
internal data class WidgetRequest(val act: WidgetAct, val time: Long? = null)
internal object WidgetRequests {
    private var next: WidgetRequest? = null
    fun leave(request: WidgetRequest) { next = request }
    fun take(): WidgetRequest? = next.also { next = null }
}

/** The way in from a widget. Not exported: only this app's own widgets can open it. */
class WidgetDoorActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val act = WidgetAct.entries.firstOrNull { it.name == intent.action }
        if (savedInstanceState == null && act != null) {
            WidgetRequests.leave(WidgetRequest(act, intent.data?.lastPathSegment?.toLongOrNull()))
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
        finish()
    }

    internal companion object {
        fun intent(c: Context, act: WidgetAct, time: Long? = null): Intent =
            Intent(c, WidgetDoorActivity::class.java).setAction(act.name).setData(Uri.parse("apkinstaller://widget/" + (time ?: "app"))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

/** Keeps the widgets in step with the app. Does nothing while there are none. */
internal object Widgets {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private var following = false

    /** From the main thread, once in the life of the process. */
    @OptIn(FlowPreview::class)
    fun follow(c: Context) {
        if (following) return
        following = true
        val app = c.applicationContext
        scope.launch {
            combine(InstallController.state, InstallHistory.entries, InstallHistory.unreadable, AppSettings.state) { state, _, _, _ -> state }.collectLatest { state ->
                drawAll(app)
                // Two faces depend on the time as well. Android's own half-hour round covers a process that ended.
                if (state.active && state.message == InstallController.SENT) { delay(ANSWER_PATIENCE_MS + 1_000); drawAll(app) }
                else if (state.message == InstallController.SUCCESS || state.failure != null) { delay(RESULT_SHOWN_MS + 1_000); drawAll(app) }
            }
        }
    }

    fun launch(work: suspend CoroutineScope.() -> Unit) = scope.launch(block = work)

    private fun placed(c: Context, kind: Class<out InstallerWidget>): IntArray =
        runCatching { AppWidgetManager.getInstance(c)?.getAppWidgetIds(ComponentName(c, kind)) }.getOrNull() ?: IntArray(0)

    suspend fun drawAll(c: Context) = KINDS.forEach { draw(c, it, placed(c, it)) }

    suspend fun draw(c: Context, kind: Class<out InstallerWidget>, widgets: IntArray) {
        if (widgets.isEmpty()) return
        if (kind == LastInstallsWidget::class.java) InstallHistory.settle(c)
        val faces = WidgetFaces(c)
        for (widget in widgets) {
            val names = WidgetNames.allowed(c, widget)
            runCatching { put(c, widget) { room -> if (kind == WaitingInstallWidget::class.java) waiting(c, faces, room, names) else last(c, faces, room, names) } }
        }
    }

    private fun door(c: Context, act: WidgetAct, time: Long? = null): PendingIntent =
        if (act == WidgetAct.HISTORY_ON) PendingIntent.getBroadcast(c, 0, Intent(c, LastInstallsWidget::class.java).setAction(LastInstallsWidget.TURN_ON), FLAGS)
        else PendingIntent.getActivity(c, 0, WidgetDoorActivity.intent(c, act, time), FLAGS)

    private fun waiting(c: Context, faces: WidgetFaces, room: WidgetRoom, names: Boolean): RemoteViews {
        val state = InstallController.state.value
        val canOpen = completedPackageForLaunch(state)?.let { installedAppLaunchIntent(c, it) != null } == true
        return faces.message(waitingFace(state, names, InstallController.resultAge(c), InstallController.sentAge(), canOpen), room) { door(c, it) }
    }

    private fun last(c: Context, faces: WidgetFaces, room: WidgetRoom, names: Boolean): RemoteViews {
        val entries = InstallHistory.entries.value
        historyFace(entries, AppSettings.keepHistory(c), InstallHistory.unreadable.value)?.let { face -> return faces.message(face, room) { door(c, it) } }
        val px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 52f, c.resources.displayMetrics).toInt().coerceIn(48, 208)
        return faces.list(widgetLines(c, entries.take(6), names), room, { InstalledApps.icon(c, it, px) }) { door(c, WidgetAct.HISTORY, it) }
    }

    /** Android gives two sizes: one for each way of holding the phone. */
    private fun put(c: Context, widget: Int, picture: (WidgetRoom) -> RemoteViews) {
        val manager = AppWidgetManager.getInstance(c) ?: return
        val options = manager.getAppWidgetOptions(widget)
        fun size(name: String, usual: Int) = options.getInt(name).takeIf { it > 0 } ?: usual
        val upright = WidgetRoom(size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320), size(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160))
        val sideways = WidgetRoom(size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, upright.width), size(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, upright.height))
        manager.updateAppWidget(widget, if (upright == sideways) picture(upright) else RemoteViews(picture(sideways), picture(upright)))
    }

    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    private val KINDS = listOf(WaitingInstallWidget::class.java, LastInstallsWidget::class.java)
}

internal fun widgetLines(c: Context, entries: List<HistoryEntry>, names: Boolean, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): List<WidgetLine> =
    historyLines(entries, names, today, zone, { DateFormat.getTimeFormat(c).format(Date(it)) }, { it.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()) }) {
        DateUtils.formatDateTime(c, it.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(), DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR)
    }

/** Android asks for a picture when a widget is placed or resized, and every half hour. */
abstract class InstallerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, widgets: IntArray) = draw(context, widgets)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, widget: Int, options: Bundle) = draw(context, intArrayOf(widget))
    override fun onDeleted(context: Context, widgets: IntArray) = WidgetNames.remove(context, widgets)
    override fun onRestored(context: Context, old: IntArray, new: IntArray) = WidgetNames.rename(context, old, new)

    private fun draw(context: Context, widgets: IntArray) {
        val app = context.applicationContext
        AppSettings.load(app)
        InstallController.initialize(app)
        val pending = goAsync()
        Widgets.launch { try { Widgets.draw(app, this@InstallerWidget.javaClass, widgets) } finally { pending?.finish() } }
    }
}

class WaitingInstallWidget : InstallerWidget()

class LastInstallsWidget : InstallerWidget() {
    override fun onReceive(context: Context, intent: Intent) {
        // Only this app can send this: the receiver is not exported.
        if (intent.action == TURN_ON) {
            AppSettings.update(context.applicationContext) { it.copy(history = true) }
            InstallController.initialize(context.applicationContext)
            val pending = goAsync()
            Widgets.launch { try { Widgets.drawAll(context.applicationContext) } finally { pending?.finish() } }
        } else super.onReceive(context, intent)
    }
    internal companion object { const val TURN_ON = "com.goreecloud.apkinstaller.HISTORY_ON" }
}
