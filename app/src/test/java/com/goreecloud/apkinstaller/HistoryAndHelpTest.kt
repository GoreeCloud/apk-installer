package com.goreecloud.apkinstaller

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import org.junit.Assert.*
import org.junit.Test

class HistoryAndHelpTest {
    private val entry = HistoryEntry(1_766_000_000_000, "com.example.app", "Tab\there\nNew line & ünï", "1.0", 7, 1234, "ab".repeat(32), "cd".repeat(32), 3, 0, "")

    @Test fun historySurvivesAwkwardTextAndDropsDamagedLines() {
        val line = encodeHistory(entry)
        assertFalse(line.contains('\n'))
        assertEquals(entry, decodeHistory(line))
        // One field fewer is a record from before the replaced version was kept. Two fewer is damage.
        assertEquals(entry, decodeHistory(line.substringBeforeLast('\t')))
        for (bad in listOf("", "x", line.substringBeforeLast('\t').substringBeforeLast('\t'), line + "\textra", "%ZZ\t".repeat(10), "a".repeat(9000))) assertNull(decodeHistory(bad))
    }

    @Test fun historySearchCoversNamesVersionsAndFingerprints() {
        val other = entry.copy(label = "Maps", packageName = "org.maps", version = "2.5", sha256 = "ff".repeat(32))
        val all = listOf(entry, other)
        assertEquals(all, searchHistory(all, "  "))
        assertEquals(listOf(other), searchHistory(all, "MAPS"))
        assertEquals(listOf(other), searchHistory(all, "2.5"))
        assertEquals(listOf(other), searchHistory(all, "ffff"))
        assertTrue(searchHistory(all, "nothing").isEmpty())
    }

    @Test fun exportCannotRunFormulas() {
        val csv = historyCsv(listOf(entry.copy(label = "=HYPERLINK(\"x\")", status = 4, reason = "INSTALL_FAILED_INVALID_APK")))
        assertTrue(csv.contains("\"'=HYPERLINK(\"\"x\"\")\""))
        assertTrue(csv.contains("Not installed"))
        assertEquals(2, csv.trim().split("\r\n").size)
    }

    @Test fun failuresGetACauseAndANextStep() {
        assertEquals("Signed by someone else", explainFailure(5, "INSTALL_FAILED_UPDATE_INCOMPATIBLE: Existing package signatures do not match").title)
        assertEquals("Part of the app is missing", explainFailure(4, "INSTALL_FAILED_MISSING_SPLIT: Missing split for com.example").title)
        assertEquals("Installation canceled", explainFailure(3, "INSTALL_FAILED_ABORTED: User rejected permissions").title)
        assertEquals("Status 4 · INSTALL_PARSE_FAILED_NO_CERTIFICATES", explainFailure(4, "INSTALL_PARSE_FAILED_NO_CERTIFICATES: x").code)
        for (status in 1..9) explainFailure(status, null).let { assertTrue(it.title.isNotBlank() && it.cause.isNotBlank() && it.next.isNotBlank()) }
        assertTrue(explainFailure(2, "INSTALL_FAILED_VERIFICATION_FAILURE").next.contains("real warning"))
        assertNull(failureReason("no code here"))
        assertNull(failureReason(null))
    }

    @Test fun reportsContainOnlyReviewedText() {
        assertFalse(reportBody(false, "It stopped", "", null).contains("Details"))
        val body = reportBody(true, "Sort by size", "Often", "Android 15")
        assertTrue(body.contains("**What would help**\nSort by size") && body.endsWith("Android 15"))
        val link = reportLink(false, "A & B", "x=1&y=2")
        assertTrue(link.startsWith("https://github.com/GoreeCloud/apk-installer/issues/new?title=Problem%3A+A+%26+B&body="))
        assertFalse(link.contains("&y=2"))
    }

    @Test fun savedAppsInPartsUseOurNamesAndOpenAgain() {
        val files = listOf("one", "two").map { File.createTempFile("evil..", ".apk").apply { writeText(it); deleteOnExit() } }
        val out = ByteArrayOutputStream()
        writeApp(files, out)
        val names = mutableListOf<String>()
        ZipInputStream(out.toByteArray().inputStream()).use { zip -> while (true) names += (zip.nextEntry ?: break).name }
        assertEquals(listOf("base.apk", "part-1.apk"), names)
        val single = ByteArrayOutputStream().also { writeApp(files.take(1), it) }
        assertEquals("one", single.toString())
        val app = InstalledApp("com.example", "Ex/am:ple", "1.0/2", 1, files, 0, false)
        assertEquals("Ex am ple 1.02.apks", app.saveName)
    }

    @Test fun androidNamesMatchApiLevels() {
        assertEquals("Android 8", androidVersion(26)); assertEquals("Android 12L", androidVersion(32))
        assertEquals("Android 13", androidVersion(33)); assertEquals("Android 15", androidVersion(35))
    }
}
