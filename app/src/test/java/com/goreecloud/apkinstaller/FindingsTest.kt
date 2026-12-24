package com.goreecloud.apkinstaller

import org.junit.Assert.*
import org.junit.Test

class FindingsTest {
    private val good = FindingInput(35, 35, VersionRelationship.UNAVAILABLE, SignerReview(SignerStatus.CONFIRMED, listOf("a")),
        AbiMatch.OVERLAP, emptyList(), null, PackageContents(1, 0, 0, 0, 1, debuggable = false, clearText = false))
    private fun levels(i: FindingInput) = reviewFindings(i).map { it.level }
    private fun has(i: FindingInput, level: FindingLevel, words: String) =
        assertTrue(words, reviewFindings(i).any { it.level == level && it.title.contains(words) })

    @Test fun quietAppHasNoFindingsButIsNotCalledSafe() {
        assertTrue(reviewFindings(good).isEmpty())
        assertEquals("Nothing unusual found", headline(emptyList()).text)
        val all = listOf(good, good.copy(signer = good.signer.copy(match = SignerMatch.SAME)))
        assertFalse(all.flatMap(::reviewFindings).any { (it.title + it.detail).contains("safe", true) })
    }

    @Test fun thingsAndroidRefusesComeFirst() {
        has(good.copy(signer = SignerReview(SignerStatus.REFUSED)), FindingLevel.STOP, "signature isn't valid")
        has(good.copy(signer = good.signer.copy(match = SignerMatch.DIFFERENT)), FindingLevel.STOP, "Signed by someone else")
        has(good.copy(version = VersionRelationship.OLDER), FindingLevel.STOP, "Older")
        has(good.copy(abi = AbiMatch.NO_OVERLAP), FindingLevel.STOP, "different processor")
        has(good.copy(missingParts = listOf("the part for your screen")), FindingLevel.STOP, "missing")
        has(good.copy(targetSdk = 23), FindingLevel.STOP, "Too old")
        val mixed = good.copy(version = VersionRelationship.OLDER, permissions = listOf("android.permission.SYSTEM_ALERT_WINDOW"),
            signer = good.signer.copy(match = SignerMatch.SAME))
        assertEquals(listOf(FindingLevel.STOP, FindingLevel.CHECK, FindingLevel.GOOD), levels(mixed))
        assertEquals("Android will probably refuse this", headline(reviewFindings(mixed)).text)
    }

    @Test fun oldAppsAreJudgedByTheDevice() {
        assertEquals(24, lowestAllowedTarget(35)); assertEquals(23, lowestAllowedTarget(34)); assertEquals(1, lowestAllowedTarget(33))
        has(good.copy(deviceSdk = 33, targetSdk = 22), FindingLevel.CHECK, "permissions at install")
        assertTrue(reviewFindings(good.copy(deviceSdk = 33, targetSdk = 23)).isEmpty())
    }

    @Test fun powerfulAndNewPermissionsAreNamed() {
        val i = good.copy(permissions = listOf("android.permission.BIND_ACCESSIBILITY_SERVICE", "android.permission.CAMERA"),
            changes = PermissionChanges(listOf("android.permission.CAMERA", "android.permission.INTERNET"), emptyList()))
        val f = reviewFindings(i)
        assertTrue(f.any { it.title == "Asks for powerful access" && it.detail.contains("control the screen") })
        val added = f.single { it.title == "Wants more than before" }
        assertTrue(added.detail.contains("camera") && !added.detail.contains("internet"))
        assertEquals("2 things to check", headline(f).text)
    }

    @Test fun unknownPermissionsGetNoInventedMeaning() {
        assertNull(describePermission("com.example.CAMERA"))
        assertNull(describePermission("android.permission.MADE_UP"))
        assertFalse(describePermission("android.permission.FOREGROUND_SERVICE_CAMERA")!!.sensitive)
        assertTrue(describePermission("android.permission.QUERY_ALL_PACKAGES")!!.special)
    }

    @Test fun fingerprintComparisonNeedsAFullValue() {
        val hash = "ab".repeat(32)
        assertEquals(true, compareFingerprint("AB:".repeat(32), hash))
        assertEquals(true, compareFingerprint(hash.chunked(4).joinToString(" "), hash))
        assertEquals(false, compareFingerprint("cd".repeat(32), hash))
        for (bad in listOf("", "ab", hash.dropLast(1), hash + "0", "zz".repeat(32))) assertNull(compareFingerprint(bad, hash))
    }
}
