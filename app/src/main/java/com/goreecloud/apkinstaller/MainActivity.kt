package com.goreecloud.apkinstaller

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var launchRefresh by mutableIntStateOf(0)
    private var around by mutableStateOf(Surroundings())
    private var asked by mutableStateOf<WidgetRequest?>(null)
    private var historyFor by mutableStateOf<WidgetRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppSettings.load(applicationContext)
        InstallController.initialize(applicationContext)
        if (savedInstanceState == null) receivePackage(intent)
        setContent {
            val state by InstallController.state.collectAsState()
            val settings by AppSettings.state.collectAsState()
            val history by InstallHistory.entries.collectAsState()
            val dark = when (settings.theme) {
                ThemeChoice.SYSTEM -> isSystemInDarkTheme()
                ThemeChoice.LIGHT -> false
                ThemeChoice.DARK -> true
            }
            LaunchedEffect(settings.screenshots, settings.recents) { applyScreenshots(settings) }
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) InstallController.import(applicationContext, uri)
            }
            var saving by rememberSaveable { mutableStateOf<String?>(null) }
            val apkSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(IncomingPackage.APK_MIME)) { saveApp(saving, it); saving = null }
            val setSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { saveApp(saving, it); saving = null }
            val csvSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { if (it != null) saveHistory(it) }
            val completed = completedPackageForLaunch(state)
            val canOpen = remember(completed, launchRefresh) { completed?.let { installedAppLaunchIntent(this, it) != null } == true }
            LaunchedEffect(completed) { around = around.copy(openFailed = false) }
            LaunchedEffect(state.pending) { around = around.copy(confirmFailed = false) }
            // A widget asked for something. The screen may have changed since it was drawn, so check again.
            LaunchedEffect(asked) {
                val request = asked ?: return@LaunchedEffect
                asked = null
                val free = !state.busy && !state.active && state.preview == null
                when (request.act) {
                    WidgetAct.CONTINUE -> if (state.pending && !InstallController.continueConfirmation(this@MainActivity)) around = around.copy(confirmFailed = true)
                    WidgetAct.CHOOSE -> if (free) picker.launch(arrayOf("*/*"))
                    WidgetAct.OPEN_RESULT -> if (completed != null && !openCompletedApp(this@MainActivity, completed)) around = around.copy(openFailed = true)
                    WidgetAct.HISTORY -> if (free) { InstallController.clear(applicationContext); historyFor = request }
                    WidgetAct.OPEN_APP, WidgetAct.HISTORY_ON -> Unit
                }
            }
            InstallerTheme(dark) {
                InstallerApp(state, settings, history, around.copy(canOpen = canOpen), Actions(
                    choose = { picker.launch(arrayOf("*/*")) },
                    install = { InstallController.install(applicationContext) },
                    allowSource = {
                        go(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                    },
                    confirm = { if (!InstallController.continueConfirmation(this)) around = around.copy(confirmFailed = true) },
                    check = { InstallController.checkUnresolved(applicationContext) },
                    cancel = { InstallController.requestCancellation(applicationContext) },
                    clear = { InstallController.clear(applicationContext) },
                    open = {
                        if (completed != null && !openCompletedApp(this, completed)) {
                            around = around.copy(openFailed = true)
                            launchRefresh++
                        }
                    },
                    togglePart = InstallController::togglePart,
                    settings = { AppSettings.update(applicationContext, it) },
                    removeEntry = { InstallHistory.remove(applicationContext, it) },
                    clearHistory = { InstallHistory.clear(applicationContext) },
                    exportHistory = { csvSaver.launch("APK Installer history.csv") },
                    saveApp = {
                        saving = it.packageName
                        around = around.copy(notice = null)
                        if (it.inParts) setSaver.launch(it.saveName) else apkSaver.launch(it.saveName)
                    },
                    launchApp = { installedAppLaunchIntent(this, it)?.let(::go) },
                    appInfo = { go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$it"))) },
                    link = { go(Intent(Intent.ACTION_VIEW, Uri.parse(it))) },
                    copy = { getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("APK Installer", it)) }
                ), historyFor = historyFor)
            }
        }
    }

    private fun go(intent: Intent): Boolean = try { startActivity(intent); true } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { false }

    private fun applyScreenshots(s: SettingsState) {
        if (s.screenshots == ScreenshotChoice.BLOCK) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(s.recents && s.screenshots != ScreenshotChoice.BLOCK)
    }

    private fun saveApp(packageName: String?, target: Uri?) {
        if (packageName == null || target == null) return
        around = around.copy(savingApp = packageName, notice = null)
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                InstalledApps.list(applicationContext).firstOrNull { it.packageName == packageName }
                    ?.let { InstalledApps.save(applicationContext, it, target) } == true
            }
            around = around.copy(savingApp = null, notice = if (saved) "Saved and checked." else "The copy couldn't be saved. Check your free space and try again.")
        }
    }

    private fun saveHistory(target: Uri) {
        val text = historyCsv(InstallHistory.entries.value)
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { contentResolver.openOutputStream(target, "wt")?.use { it.write(text.toByteArray()) } }
        }
    }

    override fun onResume() {
        super.onResume()
        launchRefresh++
        WidgetRequests.take()?.let { asked = it }
        InstallController.refreshInstallPermission(applicationContext)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) AppSettings.left(applicationContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receivePackage(intent)
    }

    private fun receivePackage(intent: Intent) {
        val uri = runCatching { IncomingPackage.read(intent) }.getOrNull() ?: return
        InstallController.import(applicationContext, uri)
    }
}
