package com.goreecloud.apkinstaller

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import java.time.LocalDate
import java.time.ZoneId

/**
 * Asks whether a widget may show app names, because other people can see a home screen. Android opens this when
 * a widget is added, and again when the person edits it. The careful choice is made beforehand.
 */
class WidgetSetupActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widget = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val answer = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
        // Leaving without an answer adds no widget.
        setResult(RESULT_CANCELED, answer)
        val kind = AppWidgetManager.getInstance(this)?.getAppWidgetInfo(widget)?.provider?.takeIf { it.packageName == packageName }?.className
        val shown = listOf(WaitingInstallWidget::class.java, LastInstallsWidget::class.java).firstOrNull { it.name == kind }
        if (shown == null) { finish(); return }
        enableEdgeToEdge()
        // Nothing may lie over the question while it is answered.
        window.decorView.filterTouchesWhenObscured = true
        AppSettings.load(applicationContext)
        InstallController.initialize(applicationContext)
        setContent {
            val theme = AppSettings.state.collectAsState().value.theme
            InstallerTheme(if (theme == ThemeChoice.SYSTEM) isSystemInDarkTheme() else theme == ThemeChoice.DARK) {
                var names by rememberSaveable { mutableStateOf(WidgetNames.allowed(this, widget)) }
                WidgetQuestion(shown == LastInstallsWidget::class.java, names, !WidgetNames.chosen(this, widget), { names = it }) {
                    WidgetNames.allow(applicationContext, widget, names)
                    val app = applicationContext
                    Widgets.launch { Widgets.draw(app, shown, intArrayOf(widget)) }
                    setResult(RESULT_OK, answer)
                    finish()
                }
            }
        }
    }
}

@Composable
internal fun WidgetQuestion(last: Boolean, names: Boolean, new: Boolean, onChoose: (Boolean) -> Unit, onDone: () -> Unit) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val activity = LocalActivity.current
    if (activity != null) SideEffect {
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            isAppearanceLightStatusBars = !last && !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                // The waiting widget is green itself, so it gets a lighter place to stand on.
                val ground = if (last) fieldColor else MaterialTheme.colorScheme.surfaceContainerHighest
                Box(Modifier.fillMaxWidth().background(ground).statusBarsPadding().padding(horizontal = 24.dp, vertical = 44.dp), contentAlignment = Alignment.Center) { Example(last, names) }
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = 26.dp)) {
                    PageTitle("Show app names?")
                    Soft("Other people can see your home screen.", Modifier.padding(top = 6.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    Column(Modifier.selectableGroup()) {
                        Choice(!names, "Hide app names", if (last) "Shows only what happened and when" else "Shows only that an app is waiting") { onChoose(false) }
                        Choice(names, "Show app names", "Also shows icons and versions".takeIf { last } ?: "Also shows the version") { onChoose(true) }
                    }
                }
            }
            MainButton(if (new) "Add widget" else "Save", onDone, Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 14.dp))
        }
    }
}

@Composable
private fun Choice(chosen: Boolean, title: String, detail: String, onChoose: () -> Unit) {
    Row(Modifier.fillMaxWidth().selectable(chosen, role = Role.RadioButton, onClick = onChoose).heightIn(min = 56.dp).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        RadioButton(chosen, null)
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleMedium); Soft(detail) }
    }
}

/** Keeps every touch, so the example only shows. */
private class Still(context: Context) : FrameLayout(context) {
    init { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
    override fun onInterceptTouchEvent(event: MotionEvent) = true
}

/** The real widget with invented apps, so the choice can be seen at once. The words below say the same. */
@Composable
private fun Example(last: Boolean, names: Boolean) = AndroidView({ Still(it) }, Modifier.widthIn(max = 344.dp).fillMaxWidth().height(160.dp).clearAndSetSemantics { }) { place ->
    val context = place.context
    // The example is at most as wide as the screen allows, so a narrow phone sees the narrow widget.
    val room = WidgetRoom(minOf(344, context.resources.configuration.screenWidthDp - 48), 160)
    val faces = WidgetFaces(context)
    val views = if (last) faces.list(widgetLines(context, exampleHistory(), names), room, { null }) { null }
        else faces.message(waitingFace(ScreenState(active = true, pending = true, subject = SubmissionSubject.from("org.example.fern", "Fern Notes", "4.2", 42)), names, null, null, false), room) { null }
    place.removeAllViews()
    place.addView(views.apply(context, place))
}

/** The invented apps of the approved drawings. */
internal fun exampleHistory(today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): List<HistoryEntry> {
    fun entry(name: String, version: String, previous: String?, back: Long, hour: Int, minute: Int, status: Int = 0, reason: String = "") =
        HistoryEntry(today.minusDays(back).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli(), "org.example." + name.substringBefore(' ').lowercase(), name, version, 1, 1, "", "", 1, status, reason, previous)
    return listOf(entry("Fern Notes", "4.2", "4.1", 0, 9, 41), entry("Tidewater Radio", "2.0", "", 0, 8, 15),
        entry("Pocket Atlas", "7.3", null, 1, 18, 2, 5, "INSTALL_FAILED_UPDATE_INCOMPATIBLE"), entry("Kiln", "1.9", "1.8", 3, 12, 30))
}
