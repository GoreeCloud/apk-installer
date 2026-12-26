package com.goreecloud.apkinstaller

import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.goreecloud.ui.material3.GoreeCloudTheme
import com.goreecloud.ui.material3.GoreeDestination
import com.goreecloud.ui.material3.GoreeFloatingNavigationBar

/** Everything a screen can ask for. Screens hold no Android or session logic. */
internal class Actions(
    val choose: () -> Unit = {}, val install: () -> Unit = {}, val allowSource: () -> Unit = {},
    val confirm: () -> Unit = {}, val check: () -> Unit = {}, val cancel: () -> Unit = {}, val clear: () -> Unit = {},
    val open: () -> Unit = {}, val togglePart: (String) -> Unit = {},
    val settings: ((SettingsState) -> SettingsState) -> Unit = {},
    val removeEntry: (HistoryEntry) -> Unit = {}, val clearHistory: () -> Unit = {}, val exportHistory: () -> Unit = {},
    val saveApp: (InstalledApp) -> Unit = {}, val launchApp: (String) -> Unit = {}, val appInfo: (String) -> Unit = {},
    val link: (String) -> Unit = {}, val copy: (String) -> Unit = {}
)

/** Short-lived facts the activity knows and the screens show. */
internal data class Surroundings(
    val canOpen: Boolean = false, val openFailed: Boolean = false, val confirmFailed: Boolean = false,
    val savingApp: String? = null, val notice: String? = null
)

internal val ScreenState.idleStart: Boolean get() =
    !busy && !active && preview == null && archive == null && problem == null && message == ScreenState().message

private enum class Tab(val id: String, val label: String) { OPEN("open", "Open"), APPS("apps", "Apps"), HISTORY("history", "History"), SETTINGS("settings", "Settings") }

@Composable
internal fun InstallerApp(state: ScreenState, settings: SettingsState, history: List<HistoryEntry>, around: Surroundings,
                          actions: Actions, startTab: String = "open", startPage: String? = null, historyFor: WidgetRequest? = null) {
    var tab by rememberSaveable { mutableStateOf(startTab) }
    LaunchedEffect(historyFor) { if (historyFor != null) tab = Tab.HISTORY.id }
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val field = state.idleStart && settings.welcomed && tab == Tab.OPEN.id && !wide
    // White status bar icons over the green field, dark ones over light pages.
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val welcome = state.idleStart && !settings.welcomed
    val activity = LocalActivity.current
    if (activity != null) SideEffect {
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            isAppearanceLightStatusBars = !dark && !field && !welcome
            isAppearanceLightNavigationBars = !dark && !welcome
        }
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when {
            !state.idleStart -> Flow(state, around, actions)
            !settings.welcomed -> Welcome(actions)
            else -> Box {
                if (tab != Tab.OPEN.id) BackHandler { tab = Tab.OPEN.id }
                val glyphs = mapOf(Tab.OPEN to Glyphs.Open, Tab.APPS to Glyphs.Apps, Tab.HISTORY to Glyphs.History, Tab.SETTINGS to Glyphs.Settings)
                val page: @Composable (PaddingValues) -> Unit = { padding ->
                    when (tab) {
                        Tab.APPS.id -> AppsPage(padding, around, actions, startApp = startPage)
                        Tab.HISTORY.id -> HistoryPage(history, settings, padding, actions, historyFor)
                        Tab.SETTINGS.id -> SettingsPage(settings, history.size, padding, actions, startPage)
                        else -> OpenPage(history, padding, actions, wide) { tab = Tab.HISTORY.id }
                    }
                }
                // On wide screens the green field sits below the status bar, beside the rail.
                if (wide) Row(Modifier.fillMaxSize().statusBarsPadding()) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.background) {
                        Spacer(Modifier.weight(1f))
                        Tab.entries.forEach { t ->
                            NavigationRailItem(tab == t.id, { tab = t.id }, { Icon(glyphs.getValue(t), null) }, label = { Text(t.label) })
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    Box(Modifier.weight(1f)) { page(WindowInsets.navigationBars.asPaddingValues()) }
                } else Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        // Fade the list out behind the floating bar instead of letting text show around it.
                        val ground = MaterialTheme.colorScheme.background
                        Box(Modifier.background(Brush.verticalGradient(0f to ground.copy(alpha = 0f), 0.35f to ground, 1f to ground))) {
                            GoreeFloatingNavigationBar(Tab.entries.map { t -> GoreeDestination(t.id, t.label) { Icon(glyphs.getValue(t), null) } }, tab, { tab = it })
                        }
                    }) { page(it) }
            }
        }
    }
}

@Composable
private fun OpenPage(history: List<HistoryEntry>, padding: PaddingValues, actions: Actions, wide: Boolean, showHistory: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = padding.calculateBottomPadding())) {
        val shape = if (wide) RoundedCornerShape(36.dp) else RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)
        Column(Modifier.padding(end = if (wide) 16.dp else 0.dp).fillMaxWidth().clip(shape).background(fieldColor)
            .statusBarsPadding().padding(horizontal = 24.dp).padding(top = 16.dp, bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("APK Installer", Modifier.fillMaxWidth(), color = Color.White.copy(alpha = 0.86f), style = MaterialTheme.typography.titleMedium)
            Parcel(fieldInk, Modifier.padding(top = 4.dp).size(216.dp))
            Text("Inspect first. Install on your terms.", Modifier.widthIn(max = 420.dp).fillMaxWidth().semantics { heading() },
                color = Color.White, style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(22.dp))
            MainButton("Choose package", actions.choose, Modifier.widthIn(max = 420.dp), glyph = Glyphs.Open,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1B502C)))
        }
        Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth().padding(bottom = 24.dp)) {
            if (history.isEmpty()) {
                GroupTitle("What you can open", Modifier.padding(horizontal = 24.dp))
                Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Soft("APK files, and apps that come in several parts as APKS, XAPK, APKM or ZIP.", style = MaterialTheme.typography.bodyLarge)
                    Soft("From another app, use Open with or Share and pick APK Installer.", style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Recent", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    TextButton(showHistory) { Text("See all") }
                }
                history.take(4).forEach { HistoryRow(it, null) }
            }
        }
    }
}

/** A full-screen task with its main action fixed at the bottom. */
@Composable
private fun Task(title: String, onClose: (() -> Unit)?, bottom: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (onClose != null) BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onClose != null) GlyphButton(Glyphs.Close, "Close", onClose) else Spacer(Modifier.width(16.dp))
            Text(title, Modifier.padding(start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.weight(1f).widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), content = content)
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally, content = bottom)
    }
}

@Composable
private fun Flow(state: ScreenState, around: Surroundings, actions: Actions) {
    val preview = state.preview
    when {
        state.busy -> Task(if (preview == null) "Inspecting" else "Installing", null, {}) {
            Moment(if (preview == null) "Looking inside" else "Handing it to Android",
                if (preview == null) "Checking the file on this device. Nothing is uploaded." else "Android will ask you to confirm next.",
                Modifier.padding(top = 48.dp), scanning = true)
        }
        state.active -> Waiting(state, around, actions)
        preview != null -> Review(preview, state.message, actions)
        state.archive != null -> ArchiveProblem(state.archive, actions)
        state.problem != null -> Task("Can't open this file", actions.clear, { MainButton("Choose package", actions.choose, glyph = Glyphs.Open) }) {
            Moment("That didn't work", state.problem, Modifier.padding(top = 32.dp), problem = true)
        }
        state.message == InstallController.SUCCESS -> Success(state, around, actions)
        state.failure != null -> Failure(state, state.failure, actions)
        else -> Task("Installation", actions.clear, { MainButton("Choose package", actions.choose, glyph = Glyphs.Open) }) {
            Moment("Result unknown", state.message, Modifier.padding(top = 32.dp))
        }
    }
}

@Composable
private fun Review(p: PackagePreview, message: String, actions: Actions) {
    val context = LocalContext.current
    val findings = remember(p) { findingsFor(p) }
    val headline = headline(findings)
    val version = comparePackageVersions(p.incomingVersionCode, p.installedVersionCode)
    val changes = remember(p) { comparePermissionRequests(p.incomingPermissions, p.installedPermissions) }
    val needsSource = message == InstallController.SOURCE_REQUIRED
    val verb = when (version) {
        VersionRelationship.NEWER -> "Update"
        VersionRelationship.SAME -> "Reinstall"
        else -> "Install"
    }
    Task("Review", actions.clear, {
        if (needsSource) {
            Soft("Android needs your permission before this app can install others.", align = TextAlign.Center)
            MainButton("Allow in Android settings", actions.allowSource, glyph = Glyphs.Link)
        } else {
            if (message == InstallController.SOURCE_ALLOWED) Soft("Permission granted. You can continue now.", align = TextAlign.Center)
            MainButton(if (headline.level == FindingLevel.STOP) "Try anyway" else verb, actions.install,
                colors = if (headline.level == FindingLevel.STOP) ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface) else ButtonDefaults.buttonColors())
        }
    }) {
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(p.icon, p.label, 76.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(p.label, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                Soft(p.packageName)
            }
        }
        Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (p.installedVersionName != null) {
                Soft(p.installedVersionName, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium)
                Icon(Glyphs.Arrow, "to", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(p.version, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium)
            Text(when (version) {
                VersionRelationship.NEWER -> "Update"
                VersionRelationship.SAME -> "Same version"
                VersionRelationship.OLDER -> "Older"
                VersionRelationship.UNAVAILABLE -> "New or hidden"
            }, Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 12.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        HorizontalDivider(Modifier.padding(top = 20.dp, bottom = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(headline.level.glyph, headline.level.spoken, Modifier.size(24.dp), tint = headline.level.color)
            Text(headline.text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.padding(vertical = 6.dp)) { findings.forEach { FindingRow(it) } }
        Soft("These checks don't scan for malware. Install apps only from sources you trust.", Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodySmall)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SignerFold(p.signer, p.partSigners)
        PermissionFold(p, changes)
        p.plan?.takeIf { it.parts.size > 1 }?.let { PartsFold(p, it, actions) }
        DeviceFold(p)
        p.contents?.let { c ->
            Fold(Glyphs.Box, "What's inside", "${c.activities + c.services + c.receivers + c.providers} components, ${c.exported} open to other apps") {
                Fact("Screens", c.activities.toString())
                Fact("Background services", c.services.toString())
                Fact("Event receivers", c.receivers.toString())
                Fact("Data providers", c.providers.toString())
                Fact("Open to other apps", c.exported.toString())
            }
        }
        FingerprintFold(p.receipt, Formatter.formatFileSize(context, p.receipt.size))
        Soft("Android asks you to confirm. Google Play Protect may offer to scan the app, which sends app details to Google.",
            Modifier.padding(vertical = 18.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SignerFold(s: SignerReview, parts: PartSignerReview?) {
    Fold(Glyphs.Key, "Signature", when (s.status) {
        SignerStatus.REFUSED -> "Not valid"
        SignerStatus.UNAVAILABLE -> "Checked by Android when you install"
        SignerStatus.CONFIRMED -> if (parts?.refused == true) "Main app valid, but a part doesn't match" else when (s.match) {
            SignerMatch.SAME -> "Valid. Same signer as the app you have"
            SignerMatch.ROTATED -> "Valid. Signer changed with proof"
            SignerMatch.DIFFERENT -> "Valid, but from a different signer"
            SignerMatch.UNKNOWN -> "Valid"
        }
    }) {
        if (s.name != null) Fact("Name in certificate", s.name)
        s.certificates.forEach { Soft("Signer fingerprint"); Print(it) }
        if (parts != null) Soft(when {
            parts.refused -> "Not every part has this signer. Open Parts to see which."
            parts.parts.values.all { it.signer == PartSigner.SAME } -> "All ${parts.parts.size + 1} parts have this signer."
            else -> "Android compares the signers of the other parts when you install."
        })
        Soft("A valid signature means the file hasn't changed since it was signed. Anyone can put any name in a certificate, so it doesn't prove who made the app.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PermissionFold(p: PackagePreview, changes: PermissionChanges?) {
    val all = p.incomingPermissions
    Fold(Glyphs.Shield, "Permissions", when {
        all == null -> "Couldn't be read"
        all.isEmpty() -> "Asks for nothing"
        changes == null -> if (all.size == 1) "Asks for 1" else "Asks for ${all.size}"
        else -> "Asks for ${all.size}. ${changes.added.size} new, ${changes.removed.size} dropped"
    }) {
        if (all == null) Soft("The list in this file isn't valid.")
        else if (all.isEmpty()) Soft("This app doesn't request any Android permissions.")
        else {
            val added = changes?.added.orEmpty().toSet()
            val sorted = remember(p) { all.map { it to describePermission(it) }
                .sortedBy { (name, words) -> when { name in added -> 0; words?.special == true -> 1; words?.sensitive == true -> 2; words != null -> 3; else -> 4 } } }
            var limit by remember(p) { mutableIntStateOf(12) }
            sorted.take(limit).forEach { (name, words) ->
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text((if (name in added) "New: " else "") + (words?.title ?: name.substringAfterLast('.')), style = MaterialTheme.typography.bodyLarge,
                        color = if (words?.special == true) GoreeCloudTheme.colors.warning else MaterialTheme.colorScheme.onSurface)
                    Soft(name, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (sorted.size > limit) TextButton({ limit += 40 }, contentPadding = PaddingValues(0.dp)) { Text("Show ${sorted.size - limit} more") }
            Soft("Requested, not granted. Android asks you about the sensitive ones when the app needs them.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PartsFold(p: PackagePreview, plan: PartPlan, actions: Actions) {
    val context = LocalContext.current
    Fold(Glyphs.Layers, "Parts", "Installing ${plan.selected.size} of ${plan.parts.size}, " + Formatter.formatFileSize(context, p.installSize)) {
        Soft("Chosen for this device. You can add languages and optional parts.")
        plan.parts.sortedWith(compareBy({ !it.selected && it.locked }, { it.kind.ordinal }, { partTitle(it) })).forEach { part ->
            val size = p.parts.firstOrNull { it.member == part.member }?.receipt?.size ?: 0L
            Row(Modifier.fillMaxWidth().toggleable(part.selected, enabled = !part.locked, role = Role.Checkbox) { actions.togglePart(part.member) }
                .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Checkbox(part.selected, null, enabled = !part.locked)
                Column(Modifier.weight(1f)) {
                    Text(partTitle(part), style = MaterialTheme.typography.bodyLarge)
                    val signature = p.partSigners?.parts?.get(part.member)
                    val signer = signature?.signer
                    val notes = listOfNotNull(if (!part.locked) null else if (part.selected) "Needed" else "For other devices",
                        "same signer".takeIf { signer == PartSigner.SAME }, "signer not checked".takeIf { signer == PartSigner.UNKNOWN })
                    if (notes.isNotEmpty()) Soft(notes.joinToString(", ").replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall)
                    if (signer?.wrong == true) {
                        Text(when (signer) {
                            PartSigner.OTHER -> "Signed by someone else"
                            PartSigner.BROKEN -> "Signature isn't valid"
                            else -> "Doesn't match the main app"
                        }, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        if (signature.certificates.isNotEmpty()) Column(Modifier.padding(top = 6.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Soft("Signer fingerprint", style = MaterialTheme.typography.bodySmall)
                            signature.certificates.forEach { Print(it) }
                        }
                    }
                }
                Soft(Formatter.formatFileSize(context, size), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun DeviceFold(p: PackagePreview) {
    val match = compareDeviceAbis(p.nativeAbis, Build.SUPPORTED_ABIS.toList())
    Fold(Glyphs.Device, "This device", if (match == AbiMatch.NO_OVERLAP) "Made for a different processor" else "Works with " + androidVersion(p.minSdk) + " and later") {
        Fact("Needs at least", androidVersion(p.minSdk))
        Fact("Built for", androidVersion(p.targetSdk))
        Fact("This device", androidVersion(Build.VERSION.SDK_INT))
        Fact("Native code for", when {
            p.nativeAbis == null -> "Unknown"
            p.nativeAbis.isEmpty() -> "Any processor"
            else -> p.nativeAbis.joinToString()
        })
        Fact("Device processor", Build.SUPPORTED_ABIS.joinToString())
    }
}

@Composable
private fun FingerprintFold(receipt: CopyReceipt, size: String) {
    Fold(Glyphs.Hash, "File fingerprint", "$size. Compare it with the publisher's") {
        Soft("SHA-256")
        Print(receipt.sha256)
        var expected by rememberSaveable(receipt.sha256) { mutableStateOf("") }
        val result = compareFingerprint(expected, receipt.sha256)
        OutlinedTextField(expected, { expected = it.take(200) }, Modifier.fillMaxWidth(), label = { Text("Paste the published fingerprint") },
            shape = MaterialTheme.shapes.medium, isError = result == false,
            supportingText = when (result) {
                true -> ({ Text("Match. This is the same file.", color = GoreeCloudTheme.colors.positive) })
                false -> ({ Text("No match. This is a different file.") })
                null -> if (expected.isBlank()) null else ({ Text("A SHA-256 fingerprint has 64 letters and numbers.") })
            })
    }
}

/** Null until a full fingerprint is entered. Spaces, colons and capitals don't matter. */
internal fun compareFingerprint(input: String, actual: String): Boolean? {
    val clean = input.filterNot { it.isWhitespace() || it == ':' || it == '-' }.lowercase()
    if (clean.length != 64 || clean.any { it !in '0'..'9' && it !in 'a'..'f' }) return null
    return clean == actual.lowercase()
}

@Composable
private fun ArchiveProblem(a: ArchivePreview, actions: Actions) {
    val context = LocalContext.current
    Task("Can't install this file", actions.clear, { MainButton("Choose package", actions.choose, glyph = Glyphs.Open) }) {
        Moment("Not this one", a.problem ?: "This format can be listed but not installed.", Modifier.padding(top = 8.dp), problem = true)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Fold(Glyphs.Box, "What's in the file", a.inventory.kind.label) {
            Fact("Files", a.inventory.fileCount.toString())
            Fact("Apps or app parts", a.inventory.apkCandidates.toString())
            Fact("Unpacked size", Formatter.formatFileSize(context, a.inventory.declaredExpandedBytes))
        }
        FingerprintFold(a.receipt, Formatter.formatFileSize(context, a.receipt.size))
    }
}

@Composable
private fun Subject(s: SubmissionSubject) {
    AppRowPlain(rememberSubjectIcon(s.packageName), s.label, s.packageName + "\nVersion " + s.version)
}

@Composable
private fun AppRowPlain(icon: android.graphics.Bitmap?, title: String, detail: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(icon, title, 48.dp)
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleMedium); Soft(detail) }
    }
}

@Composable
private fun Waiting(state: ScreenState, around: Surroundings, actions: Actions) {
    var ask by rememberSaveable { mutableStateOf(false) }
    Task("Installation", null, {
        if (around.confirmFailed) Text("Android's screen couldn't be opened. Check the status, then try again.", color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        if (state.pending) MainButton("Continue in Android", actions.confirm, glyph = Glyphs.Arrow)
        else SecondButton("Check status", actions.check)
        TextButton({ ask = true }) { Text("Cancel installation") }
    }) {
        Moment(if (state.pending) "Your turn" else "Waiting for Android",
            if (state.pending) "Android shows its own screen. Choose Install or Cancel there."
            else "Android decides the result. If it shows a security warning, read it before you go on.",
            Modifier.padding(top = 24.dp), scanning = !state.pending)
        state.subject?.let { Subject(it) }
        if (!state.pending) Soft(state.message, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, align = TextAlign.Center)
    }
    if (ask) AlertDialog({ ask = false }, title = { Text("Cancel this installation?") },
        text = { Text("Nothing changes on your device if Android hasn't finished yet.") },
        confirmButton = { TextButton({ ask = false; actions.cancel() }) { Text("Cancel installation") } },
        dismissButton = { TextButton({ ask = false }) { Text("Keep waiting") } })
}

@Composable
private fun Success(state: ScreenState, around: Surroundings, actions: Actions) {
    Task("Done", actions.clear, {
        if (around.canOpen) {
            MainButton("Open", actions.open)
            SecondButton("Choose another package", actions.choose)
        } else MainButton("Choose package", actions.choose, glyph = Glyphs.Open)
    }) {
        Column(Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AppIcon(state.subject?.let { rememberSubjectIcon(it.packageName) }, state.subject?.label ?: "A", 96.dp)
            Icon(Glyphs.Check, null, Modifier.offset(y = (-14).dp).clip(CircleShape).background(GoreeCloudTheme.colors.positive).padding(6.dp).size(20.dp),
                tint = GoreeCloudTheme.colors.onPositive)
            Text("Installation complete", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(6.dp))
            state.subject?.let { Soft(it.label + " " + it.version, style = MaterialTheme.typography.bodyLarge, align = TextAlign.Center) }
            Soft(state.message, Modifier.padding(top = 4.dp), align = TextAlign.Center)
        }
        if (around.openFailed) Text("This app couldn't be opened. It may have been removed or turned off.", color = MaterialTheme.colorScheme.error)
        else if (!around.canOpen) Soft("This app has no screen that APK Installer can open.", Modifier.fillMaxWidth(), align = TextAlign.Center)
    }
}

@Composable
private fun Failure(state: ScreenState, help: FailureHelp, actions: Actions) {
    Task("Not installed", actions.clear, { MainButton("Choose package", actions.choose, glyph = Glyphs.Open) }) {
        Moment(help.title, help.cause, Modifier.padding(top = 8.dp), problem = true)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        FindingRow(Finding(FindingLevel.NOTE, "What to do", help.next))
        state.subject?.let { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant); Subject(it) }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Soft("Android's code: " + help.code, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton({ actions.copy(help.code) }) { Text("Copy") }
        }
    }
}

private data class WelcomeStep(val title: String, val text: String)
private val welcomeSteps = listOf(
    WelcomeStep("See inside before you install", "Open an app file and get a plain summary: who signed it, what it asks for, and what changed since the version you have."),
    WelcomeStep("Android has the last word", "You confirm every installation on Android's own screen. The first time, Android also asks you to allow this app as a source."),
    WelcomeStep("It stays on your device", "Files are checked here and never uploaded. There's no account and no tracking. The app has no internet access.")
)

@Composable
internal fun Welcome(actions: Actions, startStep: Int = 0) {
    var step by rememberSaveable { mutableIntStateOf(startStep) }
    val last = step == welcomeSteps.lastIndex
    if (step > 0) BackHandler { step-- }
    Column(Modifier.fillMaxSize().background(fieldColor).safeDrawingPadding().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("APK Installer", Modifier.weight(1f), color = Color.White.copy(alpha = 0.86f), style = MaterialTheme.typography.titleMedium)
            if (!last) TextButton({ actions.settings { it.copy(welcomed = true) } }, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) { Text("Skip") }
        }
        Column(Modifier.weight(1f).widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
            Parcel(fieldInk, Modifier.align(Alignment.CenterHorizontally).size(260.dp), scanning = step == 0)
            Spacer(Modifier.height(32.dp))
            Text(welcomeSteps[step].title, Modifier.semantics { heading() }, color = Color.White, style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(12.dp))
            Text(welcomeSteps[step].text, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyLarge)
        }
        Row(Modifier.padding(vertical = 20.dp).semantics(mergeDescendants = true) { }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            welcomeSteps.indices.forEach { i ->
                Box(Modifier.size(width = if (i == step) 28.dp else 8.dp, height = 8.dp).clip(CircleShape).background(Color.White.copy(alpha = if (i == step) 1f else 0.4f)))
            }
        }
        MainButton(if (last) "Start" else "Next", { if (last) actions.settings { it.copy(welcomed = true) } else step++ },
            Modifier.widthIn(max = 480.dp).padding(bottom = 20.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1B502C)))
    }
}
