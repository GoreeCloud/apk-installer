package com.goreecloud.apkinstaller

import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.goreecloud.ui.material3.GoreeCloudTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val REPO = "https://github.com/GoreeCloud/apk-installer"

/** Page body with the readable width centered on large screens. */
@Composable
private fun Page(padding: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(bottom = padding.calculateBottomPadding() + 24.dp), content = content)
    }
}

@Composable
private fun SubPage(title: String, onBack: () -> Unit, padding: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onBack)
    Page(padding) {
        Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyphs.Back, "Back", onBack)
            Text(title, Modifier.padding(start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.padding(horizontal = 24.dp), content = content)
    }
}

// ---- Apps ----

@Composable
internal fun AppsPage(padding: PaddingValues, around: Surroundings, actions: Actions, startApp: String? = null) {
    val context = LocalContext.current
    val apps by produceState<List<InstalledApp>?>(null) { value = withContext(Dispatchers.IO) { runCatching { InstalledApps.list(context) }.getOrDefault(emptyList()) } }
    var query by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf(startApp) }
    val detail = apps?.firstOrNull { it.packageName == chosen }
    if (detail != null) { AppDetail(detail, { chosen = null }, padding, around, actions); return }
    val shown = remember(apps, query) { apps?.filter { it.label.contains(query.trim(), true) || it.packageName.contains(query.trim(), true) } }
    Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 640.dp).fillMaxSize(), contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp)) {
            item {
                Column(Modifier.padding(horizontal = 24.dp).padding(top = 20.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    PageTitle("Apps")
                    Soft("Save a copy of an app you have, or check its version.")
                    SearchField(query, { query = it }, "Search apps")
                }
            }
            when {
                shown == null -> item { Moment("Getting your apps", "This list stays on your device.", scanning = true) }
                shown.isEmpty() -> item { Moment(if (query.isBlank()) "No apps to show" else "Nothing found",
                    if (query.isBlank()) "Android isn't sharing any apps with APK Installer." else "Try part of the app's name or its package name.") }
                else -> items(shown, key = { it.packageName }) { app ->
                    AppRow({ LiveIcon(app, 44) }, app.label, app.version + "  ·  " + Formatter.formatFileSize(context, app.size), { chosen = app.packageName })
                }
            }
        }
    }
}

@Composable
private fun LiveIcon(app: InstalledApp, dp: Int) {
    val context = LocalContext.current
    val icon by produceState<android.graphics.Bitmap?>(null, app.packageName) { value = withContext(Dispatchers.IO) { InstalledApps.icon(context, app.packageName, dp * 3) } }
    AppIcon(icon, app.label, dp.dp)
}

@Composable
private fun AppDetail(app: InstalledApp, onBack: () -> Unit, padding: PaddingValues, around: Surroundings, actions: Actions) {
    val context = LocalContext.current
    SubPage("App", onBack, padding) {
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            LiveIcon(app, 76)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(app.label, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                Soft(app.packageName)
            }
        }
        Column(Modifier.padding(vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Fact("Version", app.version)
            app.versionCode?.let { Fact("Version code", it.toString()) }
            Fact("App size", Formatter.formatFileSize(context, app.size))
            Fact("Parts", app.files.size.toString())
            Fact("Last updated", formatDate(app.updated))
            if (app.system) Fact("Type", "Came with this device")
        }
        val saving = around.savingApp != null
        MainButton(if (saving) "Saving and checking" else "Save a copy", { actions.saveApp(app) }, enabled = !saving, glyph = Glyphs.Open)
        around.notice?.let { Text(it, Modifier.fillMaxWidth().padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondButton("Open", { actions.launchApp(app.packageName) }, Modifier.weight(1f))
            SecondButton("App info", { actions.appInfo(app.packageName) }, Modifier.weight(1f))
        }
        Soft(if (app.inParts) "This app has several parts, so the copy is one APKS file that APK Installer can open again. Only the app is saved, not your accounts or data."
            else "Only the app is saved, not your accounts or data.", Modifier.padding(top = 18.dp), style = MaterialTheme.typography.bodySmall)
    }
}

// ---- History ----

/** The reviewed icon, or the installed app's own when Android lets this app see it. */
@Composable
internal fun rememberSubjectIcon(packageName: String, px: Int = 216): android.graphics.Bitmap? {
    val context = LocalContext.current
    val icon by produceState(ReviewedIcon.of(packageName), packageName) {
        if (value == null) value = withContext(Dispatchers.IO) { InstalledApps.icon(context, packageName, px) }
    }
    return icon
}

@Composable
internal fun HistoryRow(e: HistoryEntry, onClick: (() -> Unit)?) {
    AppRow({ AppIcon(rememberSubjectIcon(e.packageName, 132), e.label, 44.dp) }, e.label, e.version + "  ·  " + formatDate(e.time), onClick) {
        Icon(if (e.succeeded) Glyphs.Check else Glyphs.Close, if (e.succeeded) "Installed" else "Not installed", Modifier.size(22.dp),
            tint = if (e.succeeded) GoreeCloudTheme.colors.positive else GoreeCloudTheme.colors.negative)
    }
}

@Composable
internal fun HistoryPage(entries: List<HistoryEntry>, settings: SettingsState, padding: PaddingValues, actions: Actions, request: WidgetRequest? = null) {
    var query by rememberSaveable { mutableStateOf("") }
    var chosen by remember { mutableStateOf<HistoryEntry?>(null) }
    // A tap on a widget opens one record, once. The records may still be loading.
    var opened by remember(request) { mutableStateOf(request?.time == null) }
    LaunchedEffect(request, entries) {
        if (!opened) entries.firstOrNull { it.time == request?.time }?.let { chosen = it; opened = true }
    }
    var ask by rememberSaveable { mutableStateOf(false) }
    chosen?.let { e ->
        HistoryDetail(e, { chosen = null }, { actions.removeEntry(e); chosen = null }, padding)
        return
    }
    val shown = remember(entries, query) { searchHistory(entries, query) }
    Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 640.dp).fillMaxSize(), contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp)) {
            item {
                Column(Modifier.padding(horizontal = 24.dp).padding(top = 20.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PageTitle("History", Modifier.weight(1f))
                        if (entries.isNotEmpty()) {
                            GlyphButton(Glyphs.Link, "Export history", actions.exportHistory)
                            GlyphButton(Glyphs.Trash, "Clear history", { ask = true })
                        }
                    }
                    if (entries.isNotEmpty()) SearchField(query, { query = it }, "Search history")
                }
            }
            when {
                entries.isEmpty() -> item { Moment(if (settings.history) "Nothing here yet" else "History is off",
                    if (settings.history) "Apps you install from here, and the ones Android refuses, appear in this list. It stays on your device."
                    else "You can turn it on in Settings.", Modifier.padding(top = 32.dp)) }
                shown.isEmpty() -> item { Moment("Nothing found", "Try the app's name, package name or version.") }
                else -> items(shown) { e -> HistoryRow(e) { chosen = e } }
            }
        }
    }
    if (ask) AlertDialog({ ask = false }, title = { Text("Clear all history?") }, text = { Text("Your installed apps stay. The list can't be brought back.") },
        confirmButton = { TextButton({ ask = false; actions.clearHistory() }) { Text("Clear history") } },
        dismissButton = { TextButton({ ask = false }) { Text("Keep it") } })
}

@Composable
private fun HistoryDetail(e: HistoryEntry, onBack: () -> Unit, onRemove: () -> Unit, padding: PaddingValues) {
    val context = LocalContext.current
    SubPage(if (e.succeeded) "Installed" else "Not installed", onBack, padding) {
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(rememberSubjectIcon(e.packageName), e.label, 76.dp)
            Column(Modifier.weight(1f)) {
                Text(e.label, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                Soft(e.packageName)
            }
        }
        if (!e.succeeded) explainFailure(e.status, e.reason).let { FindingRow(Finding(FindingLevel.STOP, it.title, it.cause + " " + it.next)) }
        Column(Modifier.padding(vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Fact("When", formatDate(e.time))
            Fact("Version", e.version)
            e.previous?.let { Fact("Before", it.ifEmpty { "Not installed" }) }
            Fact("Size", Formatter.formatFileSize(context, e.size))
            Fact("Parts", e.parts.toString())
            if (!e.succeeded) Fact("Android's code", explainFailure(e.status, e.reason).code)
            Spacer(Modifier.height(6.dp))
            Soft("File fingerprint (SHA-256)"); Print(e.sha256)
            e.signer.split(',').filter { it.isNotEmpty() }.forEach { Soft("Signer fingerprint"); Print(it) }
        }
        Soft("This is what happened then. The app may have changed since.", style = MaterialTheme.typography.bodySmall)
        TextButton(onRemove, Modifier.padding(top = 8.dp), contentPadding = PaddingValues(0.dp)) { Text("Remove from history") }
    }
}

// ---- Settings ----

private class SettingItem(val group: String, val title: String, val words: String, val content: @Composable () -> Unit)

@Composable
private fun <T> ChoiceRows(options: List<T>, chosen: T, label: (T) -> String, onPick: (T) -> Unit) {
    options.forEach { option ->
        Row(Modifier.fillMaxWidth().selectable(option == chosen, role = Role.RadioButton) { onPick(option) }.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RadioButton(option == chosen, null)
            Text(label(option), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun SwitchRow(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 64.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.bodyLarge); Soft(detail) }
        Switch(on, null)
    }
}

@Composable
private fun GoRow(title: String, detail: String, glyph: ImageVector = Glyphs.Next, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 64.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.bodyLarge); Soft(detail) }
        Icon(glyph, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SettingsPage(s: SettingsState, historyCount: Int, padding: PaddingValues, actions: Actions, startPage: String? = null) {
    var page by rememberSaveable { mutableStateOf(startPage) }
    var query by rememberSaveable { mutableStateOf("") }
    val back = { page = null }
    when (page) {
        "help" -> { HelpPage(back, padding); return }
        "report" -> { ReportPage(back, padding, actions); return }
        "about" -> { AboutPage(back, padding, actions); return }
        "changes" -> { ChangesPage(back, padding); return }
    }
    val items = listOf(
        SettingItem("Appearance", "Theme", "dark light color look") {
            Text("Theme", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyLarge)
            ChoiceRows(ThemeChoice.entries, s.theme, { it.label }) { t -> actions.settings { it.copy(theme = t) } }
        },
        SettingItem("Privacy", "Install history", "record log list") {
            SwitchRow("Keep install history", if (historyCount == 0) "Stored only on this device" else "$historyCount stored only on this device", s.history) { on -> actions.settings { it.copy(history = on) } }
        },
        SettingItem("Privacy", "Screenshots", "screen recording capture sharing") {
            Text("Screenshots and screen recording", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyLarge)
            ChoiceRows(ScreenshotChoice.entries, s.screenshots, { it.label }) { choice -> actions.settings { it.copy(screenshots = choice) } }
        },
        SettingItem("Privacy", "Recent apps picture", "overview recents preview") {
            if (Build.VERSION.SDK_INT >= 33) SwitchRow("Show in recent apps", "The picture of this app when you switch apps", s.recents) { on -> actions.settings { it.copy(recents = on) } }
            else Soft("Android 13 and later let you hide the picture in recent apps separately. Here, blocking screenshots hides it too.", Modifier.padding(vertical = 8.dp))
        },
        SettingItem("AI", "AI features", "artificial intelligence goreecloud openrouter key server") {
            Text("No AI features", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyLarge)
            Soft("APK Installer doesn't use AI, so there's nothing to connect here. If that changes, it stays off until you connect your own GoreeCloud AI server or OpenRouter key.", Modifier.padding(top = 2.dp, bottom = 8.dp))
        },
        SettingItem("Support", "Help", "questions faq troubleshooting") { GoRow("Help", "Common questions and fixes") { page = "help" } },
        SettingItem("Support", "Report a problem", "bug issue feedback idea feature request") { GoRow("Report a problem or idea", "You see everything before it's sent") { page = "report" } },
        SettingItem("Support", "Report a security problem", "vulnerability private") {
            GoRow("Report a security problem", "Private, on GitHub", Glyphs.Link) { actions.link("$REPO/security/advisories/new") }
        },
        SettingItem("Support", "Show the introduction", "welcome tour tips onboarding") { GoRow("Show the introduction again", "Your settings and history stay") { actions.settings { it.copy(welcomed = false) } } },
        SettingItem("About", "What's new", "changelog changes updates known issues") { GoRow("What's new", "Changes and known problems") { page = "changes" } },
        SettingItem("About", "About", "version license open source build") { GoRow("About APK Installer", "Version " + BuildConfig.VERSION_NAME) { page = "about" } }
    )
    val shown = items.filter { i -> query.isBlank() || listOf(i.title, i.group, i.words).any { it.contains(query.trim(), true) } }
    Page(padding) {
        Column(Modifier.padding(horizontal = 24.dp).padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PageTitle("Settings")
            SearchField(query, { query = it }, "Search settings")
        }
        if (shown.isEmpty()) Moment("Nothing found", "Try a word like theme, history or report.")
        Column(Modifier.padding(horizontal = 24.dp)) {
            shown.groupBy { it.group }.forEach { (group, rows) -> GroupTitle(group); rows.forEach { it.content() } }
        }
    }
}

private val questions = listOf(
    "Why does Android ask me to allow this app?" to "Android protects you from apps that install others without your knowledge. You allow APK Installer once, and you can take it back in Android settings at any time.",
    "What does a valid signature tell me?" to "The file hasn't changed since it was signed. For an update, it also shows whether the same signer made it. It doesn't tell you who the signer really is or whether the app is safe.",
    "Why does it say an app is new or hidden?" to "Android hides some installed apps from other apps. APK Installer doesn't ask to see them all, so it can't always tell.",
    "Which files can I open?" to "APK files, and APKS, XAPK, APKM and ZIP files that hold one app in several parts. Encrypted APKM files and app bundles (AAB) can't be installed.",
    "How do I add a widget?" to "Touch and hold an empty place on your home screen, choose Widgets, then APK Installer. Each widget hides app names until you allow them for that widget. To change that later, touch and hold the widget and choose its settings.",
    "Why did an XAPK game not start?" to "Some games keep their data in separate OBB files. APK Installer can't copy those. The game may download them when it starts.",
    "Why can't I go back to an older version?" to "Android refuses to replace an app with an older version. Removing the newer one first would erase its data.",
    "Does it check for malware?" to "No. It shows facts about the file. Google Play Protect and Android run their own checks. Keep them on."
)

@Composable
private fun HelpPage(back: () -> Unit, padding: PaddingValues) = SubPage("Help", back, padding) {
    questions.forEach { (q, a) -> Fold(Glyphs.Info, q, "") { Soft(a, style = MaterialTheme.typography.bodyLarge) } }
}

/** GitHub issue address. Only the text the person just reviewed goes into it. */
internal fun reportLink(idea: Boolean, title: String, body: String): String {
    fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
    return "$REPO/issues/new?title=" + enc((if (idea) "Idea: " else "Problem: ") + title.trim().take(120)) + "&body=" + enc(body.take(4000))
}

internal fun reportBody(idea: Boolean, happened: String, steps: String, details: String?): String = buildString {
    append(if (idea) "**What would help**\n" else "**What happened**\n").append(happened.trim())
    if (steps.isNotBlank()) append("\n\n").append(if (idea) "**When I'd use it**\n" else "**Steps**\n").append(steps.trim())
    if (details != null) append("\n\n**Details**\n").append(details)
}

@Composable
private fun ReportPage(back: () -> Unit, padding: PaddingValues, actions: Actions) = SubPage("Report", back, padding) {
    var idea by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf("") }
    var happened by rememberSaveable { mutableStateOf("") }
    var steps by rememberSaveable { mutableStateOf("") }
    var include by rememberSaveable { mutableStateOf(false) }
    val details = "APK Installer " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ", " + BuildConfig.REVISION + ")\n" +
        "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n" + deviceName
    val body = reportBody(idea, happened, steps, details.takeIf { include })
    ChoiceRows(listOf(false, true), idea, { if (it) "An idea" else "A problem" }) { idea = it }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(title, { title = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("In a few words") }, singleLine = true, shape = MaterialTheme.shapes.medium)
        OutlinedTextField(happened, { happened = it.take(2000) }, Modifier.fillMaxWidth(), label = { Text(if (idea) "What would help?" else "What happened, and what did you expect?") }, minLines = 3, shape = MaterialTheme.shapes.medium)
        OutlinedTextField(steps, { steps = it.take(1500) }, Modifier.fillMaxWidth(), label = { Text(if (idea) "When would you use it? (optional)" else "Steps to make it happen (optional)") }, minLines = 2, shape = MaterialTheme.shapes.medium)
    }
    SwitchRow("Include app and device details", details, include) { include = it }
    GroupTitle("What will be sent")
    // Shown without the ** marks that GitHub turns into bold headings.
    Soft(body.replace("**", ""))
    Text("Reports are public on GitHub. Leave out private information.", Modifier.padding(vertical = 14.dp), style = MaterialTheme.typography.bodyMedium)
    MainButton("Continue on GitHub", { actions.link(reportLink(idea, title, body)) }, enabled = title.isNotBlank() && happened.isNotBlank(), glyph = Glyphs.Link)
    Spacer(Modifier.height(8.dp))
    SecondButton("Copy instead", { actions.copy(title + "\n\n" + body) })
    Soft("GitHub opens in your browser. Nothing is sent until you submit it there.", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun AboutPage(back: () -> Unit, padding: PaddingValues, actions: Actions) = SubPage("About", back, padding) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Parcel(surfaceInk(), Modifier.size(140.dp))
        Text("GoreeCloud APK Installer", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Soft("Inspect first. Install on your terms.", align = TextAlign.Center)
    }
    Column(Modifier.padding(vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Fact("Version", BuildConfig.VERSION_NAME)
        Fact("Build", BuildConfig.VERSION_CODE.toString())
        Fact("Channel", "Development preview")
        Fact("Date", BuildConfig.BUILD_DATE)
        Fact("Revision", BuildConfig.REVISION)
    }
    GoRow("Source code", "GitHub, MIT license", Glyphs.Link) { actions.link(REPO) }
    GoRow("License", "The full MIT license text", Glyphs.Link) { actions.link("$REPO/blob/main/LICENSE") }
    GroupTitle("Built with")
    Soft("GoreeCloud UI (MIT). AndroidX, Jetpack Compose and Kotlin (Apache License 2.0).")
    GroupTitle("Privacy")
    Soft("The app has no internet permission, analytics, ads or account. Links open in your browser.")
}

@Composable
private fun ChangesPage(back: () -> Unit, padding: PaddingValues) = SubPage("What's new", back, padding) {
    Text(BuildConfig.VERSION_NAME, Modifier.padding(vertical = 8.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
    listOf("Two home screen widgets: Waiting install and Last installs", "A new look, in light and dark", "Installs apps that come in several parts", "Plain summary of what to check before you install",
        "Signature check, and a comparison with the app you have", "Permissions explained in plain words", "Reasons and next steps when Android refuses an app",
        "Install history with search and export", "Save a copy of an app you have", "Settings, help and problem reports").forEach {
        Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(Glyphs.Check, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            Text(it, style = MaterialTheme.typography.bodyLarge)
        }
    }
    GroupTitle("Known problems")
    Soft("Google Play Protect blocked an earlier development build. The likely reason is the permission to install apps. This app isn't released yet.\n\nFiles made for many kinds of device at once can't be installed yet. OBB game data isn't copied.")
}
