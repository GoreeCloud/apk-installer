package com.goreecloud.apkinstaller

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class ThemeChoice(val label: String) { SYSTEM("Same as device"), LIGHT("Light"), DARK("Dark") }
internal enum class ScreenshotChoice(val label: String) {
    ALLOW("Always allow"), UNTIL_LEAVING("Allow until I leave"), BLOCK("Block")
}

internal data class SettingsState(
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val screenshots: ScreenshotChoice = ScreenshotChoice.ALLOW,
    val recents: Boolean = true,
    val history: Boolean = true,
    val welcomed: Boolean = false
)

/** Local preferences only. Nothing here leaves the device. */
internal object AppSettings {
    private val mutable = MutableStateFlow(SettingsState())
    val state = mutable.asStateFlow()
    private var loaded = false
    private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        val p = prefs(c)
        fun <T : Enum<T>> pick(key: String, all: List<T>, default: T) = all.firstOrNull { it.name == p.getString(key, null) } ?: default
        mutable.value = SettingsState(
            pick("theme", ThemeChoice.entries, ThemeChoice.SYSTEM),
            // A temporary choice is never stored, so it can't outlive the visit.
            pick("screenshots", ScreenshotChoice.entries, ScreenshotChoice.ALLOW),
            p.getBoolean("recents", true), p.getBoolean("history", true), p.getBoolean("welcomed", false))
    }

    fun keepHistory(c: Context): Boolean { load(c); return mutable.value.history }

    fun update(c: Context, change: (SettingsState) -> SettingsState) {
        load(c)
        val next = change(mutable.value)
        mutable.value = next
        prefs(c).edit().putString("theme", next.theme.name)
            .putString("screenshots", (if (next.screenshots == ScreenshotChoice.UNTIL_LEAVING) ScreenshotChoice.BLOCK else next.screenshots).name)
            .putBoolean("recents", next.recents).putBoolean("history", next.history)
            .putBoolean("welcomed", next.welcomed).apply()
    }

    /** The app is no longer in front, so a temporary screenshot permission ends. */
    fun left(c: Context) {
        if (mutable.value.screenshots == ScreenshotChoice.UNTIL_LEAVING)
            update(c) { it.copy(screenshots = ScreenshotChoice.BLOCK) }
    }
}
