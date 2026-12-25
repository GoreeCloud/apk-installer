package com.goreecloud.apkinstaller

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What a widget says, without anything about how it is drawn. */
internal enum class WidgetGround { FIELD, PAPER }
internal enum class WidgetBox { SCAN, SOLID, DONE, FAILED, WIRE }
internal enum class WidgetAct { OPEN_APP, CONTINUE, CHOOSE, OPEN_RESULT, HISTORY, HISTORY_ON }

/** [brief] is the second line of the small widget, [slim] that of the slim one. */
internal data class WidgetFace(
    val ground: WidgetGround, val box: WidgetBox, val title: String, val detail: String, val brief: String = detail,
    val slim: String = detail, val button: String? = null, val slimButton: String? = button, val act: WidgetAct = WidgetAct.OPEN_APP,
    val bad: Boolean = false, val busy: Boolean = false, val smallTitle: String = title, val largeDetail: String = detail
)

/** How long a result stays on the home screen before the widget goes back to rest. */
internal const val RESULT_SHOWN_MS = 60 * 60 * 1000L
/** After this long without an answer, the widget no longer claims that Android is working. */
internal const val ANSWER_PATIENCE_MS = 60 * 1000L

/**
 * [resultAge] is the time since Android's answer and [sentAge] the time since the person continued; null when unknown.
 * Names appear only when the person allowed them for this widget, because other people can see a home screen.
 */
internal fun waitingFace(state: ScreenState, names: Boolean, resultAge: Long?, sentAge: Long?, canOpen: Boolean): WidgetFace {
    val name = state.subject?.takeIf { names }?.let { it.label + " " + it.version }
    val working = state.busy && state.message == InstallController.PREPARING || state.active && (state.message == InstallController.SUBMITTED ||
        state.message == InstallController.SENT && sentAge != null && sentAge in 0 until ANSWER_PATIENCE_MS)
    val fresh = resultAge != null && resultAge in 0 until RESULT_SHOWN_MS && !state.busy && !state.active && state.preview == null
    return when {
        state.pending -> WidgetFace(WidgetGround.FIELD, WidgetBox.SCAN, name ?: "An app is waiting", if (name != null) "Waiting for your OK" else "Android needs your OK",
            brief = "Tap to continue", button = "Continue", act = WidgetAct.CONTINUE, largeDetail = "Needs your OK")
        working -> WidgetFace(WidgetGround.FIELD, WidgetBox.SOLID, name ?: "An app", "Android is installing it", brief = "Installing", busy = true, largeDetail = "Installing")
        state.active -> WidgetFace(WidgetGround.FIELD, WidgetBox.SCAN, name ?: "An app isn't finished", "See what happened", brief = "Tap to check", button = "Check",
            smallTitle = name ?: "Not finished")
        fresh && state.message == InstallController.SUCCESS -> WidgetFace(WidgetGround.PAPER, WidgetBox.DONE, name ?: "An app is ready", "Installed",
            button = if (canOpen) "Open" else null, act = if (canOpen) WidgetAct.OPEN_RESULT else WidgetAct.OPEN_APP)
        fresh && state.failure != null -> WidgetFace(WidgetGround.PAPER, WidgetBox.FAILED, name ?: "An app was stopped", "Not installed", button = "See why", bad = true)
        else -> WidgetFace(WidgetGround.PAPER, WidgetBox.WIRE, "Nothing is waiting", "Pick an app file to check", brief = "Choose package", slim = "Check an app file",
            button = "Choose package", slimButton = "Choose", act = WidgetAct.CHOOSE, smallTitle = "Nothing waiting", largeDetail = "Check an app file")
    }
}

/** Shown instead of the list. Null when there is something to list. */
internal fun historyFace(entries: List<HistoryEntry>, keeping: Boolean, unreadable: Boolean): WidgetFace? = when {
    unreadable -> WidgetFace(WidgetGround.PAPER, WidgetBox.WIRE, "Can't show the history", "Open the app to try again", brief = "Open the app", button = "Open", bad = true,
        smallTitle = "No history", largeDetail = "Open the app")
    entries.isNotEmpty() -> null
    keeping -> WidgetFace(WidgetGround.PAPER, WidgetBox.WIRE, "No installs yet", "They show up here", brief = "Choose package", button = "Choose package", slimButton = "Choose",
        act = WidgetAct.CHOOSE)
    else -> WidgetFace(WidgetGround.PAPER, WidgetBox.WIRE, "History is off", "New installs are not kept", brief = "Turn on", slim = "Installs are not kept", button = "Turn on",
        act = WidgetAct.HISTORY_ON, largeDetail = "Nothing is kept")
}

/** One line of Last installs. [brief] is for narrow places, where the red cross already says that it failed. [packageName] is null while names are hidden, so no icon can give the app away. */
internal data class WidgetLine(val time: Long, val packageName: String?, val title: String, val detail: String, val at: String, val done: Boolean, val brief: String = detail)

/** The reason in two or three words. The app explains it in full. */
internal fun briefReason(status: Int, reason: String): String = when (failureReason(reason)) {
    "INSTALL_FAILED_UPDATE_INCOMPATIBLE", "INSTALL_FAILED_SHARED_USER_INCOMPATIBLE" -> "Different signer"
    "INSTALL_FAILED_VERSION_DOWNGRADE" -> "Older version"
    "INSTALL_FAILED_MISSING_SPLIT" -> "Part missing"
    "INSTALL_FAILED_NO_MATCHING_ABIS", "INSTALL_FAILED_CPU_ABI_INCOMPATIBLE" -> "Wrong processor"
    "INSTALL_FAILED_OLDER_SDK" -> "Newer Android needed"
    "INSTALL_FAILED_DEPRECATED_SDK_VERSION" -> "Too old"
    "INSTALL_FAILED_INSUFFICIENT_STORAGE" -> "Not enough space"
    "INSTALL_FAILED_VERIFICATION_FAILURE", "INSTALL_FAILED_VERIFICATION_TIMEOUT" -> "Security check"
    "INSTALL_FAILED_USER_RESTRICTED" -> "Not allowed"
    else -> when (status) {
        2 -> "Blocked"; 3 -> "Canceled"; 4 -> "Damaged file"; 5 -> "App conflict"; 6 -> "Not enough space"; 7 -> "Wrong device"; 8 -> "Took too long"
        else -> "No clear reason"
    }
}

/** [clock] and [day] write a time of day and a date the way this phone does. */
internal fun historyLines(entries: List<HistoryEntry>, names: Boolean, today: LocalDate, zone: ZoneId, clock: (Long) -> String, weekday: (LocalDate) -> String, day: (LocalDate) -> String): List<WidgetLine> =
    entries.map { e ->
        val date = Instant.ofEpochMilli(e.time).atZone(zone).toLocalDate()
        val at = when {
            date == today -> clock(e.time)
            date == today.minusDays(1) -> "Yesterday"
            date.isBefore(today) && date.isAfter(today.minusDays(7)) -> weekday(date)
            else -> day(date)
        }
        val before = e.previous
        val detail = when {
            !e.succeeded -> if (names) "Not installed. " + briefReason(e.status, e.reason) else if (e.status == 3) "Canceled" else "Android refused it"
            before == null -> if (names) "Version " + e.version else "An app"
            before.isEmpty() -> if (names) "New app, " + e.version else "A new app"
            before == e.version -> if (names) e.version + " again" else "The same version"
            else -> if (names) before + " to " + e.version else "An update"
        }
        WidgetLine(e.time, e.packageName.takeIf { names }, if (names) e.label else if (e.succeeded) "Installed" else "Not installed", detail, at, e.succeeded,
            if (names && !e.succeeded) briefReason(e.status, e.reason) else detail)
    }

/** The place Android gives a widget, in dp. */
internal data class WidgetRoom(val width: Int, val height: Int)
internal enum class WidgetShape { WIDE, NARROW, SMALL, SLIM, LARGE_TEXT }

/** Four columns can be as narrow as 265 dp and two as narrow as 110 dp, depending on the home screen. */
internal fun shapeFor(room: WidgetRoom, fontScale: Float): WidgetShape = when {
    room.height < 130 -> WidgetShape.SLIM
    room.width < 200 -> WidgetShape.SMALL
    fontScale >= 1.3f && room.height >= 180 && room.width >= 300 -> WidgetShape.LARGE_TEXT
    room.width < 300 -> WidgetShape.NARROW
    else -> WidgetShape.WIDE
}
internal fun rowsFor(room: WidgetRoom, fontScale: Float): Int = ((room.height - 20) / if (fontScale >= 1.3f) 80 else 60).coerceIn(1, 6)
