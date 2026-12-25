package com.goreecloud.apkinstaller

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class WidgetFactsTest {
    private val subject = requireNotNull(SubmissionSubject.from("org.example.fern", "Fern Notes", "4.2", 42))
    private fun face(state: ScreenState, names: Boolean = true, resultAge: Long? = 1000, sentAge: Long? = 1000, canOpen: Boolean = true) = waitingFace(state, names, resultAge, sentAge, canOpen)
    private val states = listOf(
        ScreenState(active = true, pending = true, subject = subject, message = "x"),
        ScreenState(active = true, subject = subject, message = InstallController.SUBMITTED),
        ScreenState(active = true, subject = subject, message = "An earlier installation is unresolved."),
        ScreenState(subject = subject, message = InstallController.SUCCESS),
        ScreenState(subject = subject, message = "x", failure = explainFailure(5, null)), ScreenState())

    @Test fun eachStateHasItsOwnFaceAndAction() {
        assertEquals(listOf(WidgetAct.CONTINUE, WidgetAct.OPEN_APP, WidgetAct.OPEN_APP, WidgetAct.OPEN_RESULT, WidgetAct.OPEN_APP, WidgetAct.CHOOSE), states.map { face(it).act })
        assertEquals(listOf(WidgetBox.SCAN, WidgetBox.SOLID, WidgetBox.SCAN, WidgetBox.DONE, WidgetBox.FAILED, WidgetBox.WIRE), states.map { face(it).box })
        assertEquals("Continue", face(states[0]).button)
        assertTrue(face(states[1]).busy && face(states[1]).button == null)
        assertTrue(face(states[4]).bad)
    }

    @Test fun namesStayHiddenUntilAllowed() {
        for (state in states) {
            val shown = face(state, names = false)
            for (text in listOfNotNull(shown.title, shown.smallTitle, shown.detail, shown.brief, shown.slim, shown.largeDetail, shown.button))
                assertFalse(text, text.contains("Fern") || text.contains("4.2"))
        }
        assertEquals("Fern Notes 4.2", face(states[0]).title)
    }

    @Test fun neverClaimsWorkOrResultsThatAreNotKnown() {
        val sent = ScreenState(active = true, subject = subject, message = InstallController.SENT)
        assertTrue(face(sent).busy)
        for (age in listOf(null, -5L, ANSWER_PATIENCE_MS)) assertEquals("Check", face(sent, sentAge = age).button)
        for (age in listOf(null, -5L, RESULT_SHOWN_MS)) assertEquals(WidgetBox.WIRE, face(states[3], resultAge = age).box)
        assertNull(face(states[3], canOpen = false).button)
        // Reviewing a file, or a problem with one, is not an installation.
        assertEquals(WidgetAct.CHOOSE, face(ScreenState(busy = true, message = "Inspecting package…")).act)
        assertEquals(WidgetAct.CHOOSE, face(ScreenState(message = "x", problem = "y")).act)
    }

    private val today = LocalDate.of(2026, 12, 25)
    private fun entry(day: LocalDate, previous: String?, status: Int = 0, reason: String = "") =
        HistoryEntry(day.atTime(9, 41).toInstant(ZoneOffset.UTC).toEpochMilli(), "org.example.fern", "Fern Notes", "4.2", 42, 10, "a", "b", 1, status, reason, previous)
    private fun lines(names: Boolean, vararg entries: HistoryEntry) = historyLines(entries.toList(), names, today, ZoneOffset.UTC, { "9:41" }, { it.dayOfWeek.name }, { it.toString() })

    @Test fun linesSayWhatIsKnown() {
        val entries = arrayOf(entry(today, "4.1"), entry(today.minusDays(1), ""), entry(today.minusDays(3), null), entry(today.minusDays(9), "4.2"),
            entry(today.plusDays(2), null, 5, "INSTALL_FAILED_UPDATE_INCOMPATIBLE"))
        assertEquals(listOf("4.1 to 4.2", "New app, 4.2", "Version 4.2", "4.2 again", "Not installed. Different signer"), lines(true, *entries).map { it.detail })
        assertEquals("Different signer", lines(true, *entries).last().brief)
        assertEquals(listOf("9:41", "Yesterday", "TUESDAY", "2026-12-16", "2026-12-27"), lines(true, *entries).map { it.at })
        assertEquals(listOf(true, true, true, true, false), lines(true, *entries).map { it.done })
    }

    @Test fun hiddenLinesGiveNothingAway() {
        for (line in lines(false, entry(today, "4.1"), entry(today, ""), entry(today, null), entry(today, "4.2"), entry(today, null, 3), entry(today, null, 5))) {
            assertNull(line.packageName)
            assertFalse((line.title + line.detail + line.brief).contains(Regex("Fern|4\\.")))
        }
    }

    @Test fun historyExplainsAnEmptyList() {
        assertNull(historyFace(listOf(entry(today, null)), keeping = false, unreadable = false))
        assertEquals(WidgetAct.CHOOSE, historyFace(emptyList(), keeping = true, unreadable = false)?.act)
        assertEquals(WidgetAct.HISTORY_ON, historyFace(emptyList(), keeping = false, unreadable = false)?.act)
        assertEquals(true, historyFace(emptyList(), keeping = true, unreadable = true)?.bad)
    }

    @Test fun historyKeepsOlderRecordsReadable() {
        for (previous in listOf(null, "", "4.1", "?", "=")) entry(today, previous).let { assertEquals(it, decodeHistory(encodeHistory(it))) }
        val old = encodeHistory(entry(today, "4.1")).substringBeforeLast('\t')
        assertEquals(entry(today, null), decodeHistory(old))
    }

    @Test fun everyPlaceGetsAShapeThatFits() {
        assertEquals(WidgetShape.WIDE, shapeFor(WidgetRoom(344, 160), 1f))
        assertEquals(WidgetShape.NARROW, shapeFor(WidgetRoom(265, 151), 1f))
        assertEquals(WidgetShape.SMALL, shapeFor(WidgetRoom(129, 151), 1f))
        assertEquals(WidgetShape.SLIM, shapeFor(WidgetRoom(344, 72), 1f))
        assertEquals(WidgetShape.LARGE_TEXT, shapeFor(WidgetRoom(344, 188), 1.6f))
        assertEquals(WidgetShape.WIDE, shapeFor(WidgetRoom(344, 160), 1.6f))
        assertEquals(listOf(1, 2, 3, 4), listOf(72, 151, 214, 276).map { rowsFor(WidgetRoom(344, it), 1f) })
        assertEquals(2, rowsFor(WidgetRoom(344, 188), 1.6f))
    }
}
