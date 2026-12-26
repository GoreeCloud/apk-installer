package com.goreecloud.apkinstaller

import org.junit.Assert.*
import org.junit.Test

class PartSignersTest {
    private fun part(member: String, kind: PartKind, value: String? = null, selected: Boolean = true) =
        PartChoice(member, SplitDescriptor("a.b", 1, null, SplitRole.BASE), kind, value, selected)
    private val base = part("base", PartKind.BASE)
    private val x86 = part("x86", PartKind.PROCESSOR, "x86_64")
    private val arm = part("arm", PartKind.PROCESSOR, "arm64-v8a", selected = false)
    private val plan = PartPlan(listOf(base, x86, arm))
    private fun review(refused: Boolean, x: PartSigner, a: PartSigner) =
        PartSignerReview(refused, mapOf("x86" to PartSignature(x), "arm" to PartSignature(a)))
    private fun signers(r: PartSignerReview) = r.parts.mapValues { it.value.signer }

    @Test fun eachFileIsComparedWithTheMainPart() {
        val r = compareVerifiedSigners(VerifiedFile(true, listOf("k1")), mapOf(
            "same" to VerifiedFile(true, listOf("k1")), "other" to VerifiedFile(true, listOf("k2")),
            "both" to VerifiedFile(true, listOf("k1", "k2")), "broken" to VerifiedFile(false, emptyList()),
            "silent" to VerifiedFile(true, emptyList())))
        assertTrue(r.refused)
        assertEquals(mapOf("same" to PartSigner.SAME, "other" to PartSigner.OTHER, "both" to PartSigner.OTHER,
            "broken" to PartSigner.BROKEN, "silent" to PartSigner.UNKNOWN), signers(r))
        assertEquals(listOf("k2"), r.parts.getValue("other").certificates)
    }

    @Test fun nothingMatchesAnUnverifiedMainPart() {
        for (main in listOf(VerifiedFile(false, emptyList()), VerifiedFile(true, emptyList()))) {
            val r = compareVerifiedSigners(main, mapOf("a" to VerifiedFile(true, emptyList()), "b" to VerifiedFile(true, listOf("k"))))
            assertEquals(setOf(PartSigner.UNKNOWN), signers(r).values.toSet())
        }
    }

    @Test fun oneQuestionIsEnoughWhenAndroidAcceptsAll() {
        val asked = mutableListOf<List<String>>()
        val r = compareSetSigners(listOf("a", "b"), { true }) { asked.add(it); SetCheck.ACCEPTED }
        assertFalse(r.refused)
        assertEquals(mapOf("a" to PartSigner.SAME, "b" to PartSigner.SAME), signers(r))
        assertEquals(listOf(listOf("a", "b")), asked)
    }

    @Test fun theWrongPartOfASetIsNamed() {
        val r = compareSetSigners(listOf("a", "b", "c"), { true }) {
            when { "b" in it -> SetCheck.REFUSED; it == listOf("c") -> SetCheck.UNREADABLE; else -> SetCheck.ACCEPTED }
        }
        assertTrue(r.refused)
        assertEquals(mapOf("a" to PartSigner.SAME, "b" to PartSigner.MISMATCH, "c" to PartSigner.UNKNOWN), signers(r))
    }

    @Test fun unreadableOrOutOfTimeIsNeverAMatch() {
        assertEquals(mapOf("a" to PartSigner.UNKNOWN), signers(compareSetSigners(listOf("a"), { true }) { SetCheck.UNREADABLE }))
        val late = compareSetSigners(listOf("a", "b"), { false }) { SetCheck.REFUSED }
        assertTrue(late.refused)
        assertEquals(setOf(PartSigner.UNKNOWN), signers(late).values.toSet())
    }

    @Test fun findingsFollowWhatWillBeInstalled() {
        assertNull(partSignerFinding(null, plan))
        assertNull(partSignerFinding(review(false, PartSigner.SAME, PartSigner.SAME), plan))
        val wrong = partSignerFinding(review(true, PartSigner.OTHER, PartSigner.SAME), plan)!!
        assertEquals(FindingLevel.STOP, wrong.level)
        assertTrue(wrong.detail.startsWith("Processor: x86_64 was signed by someone else."))
        assertTrue(partSignerFinding(review(true, PartSigner.BROKEN, PartSigner.SAME), plan)!!.detail.contains("changed or damaged after signing"))
        assertEquals(FindingLevel.CHECK, partSignerFinding(review(true, PartSigner.SAME, PartSigner.OTHER), plan)!!.level)
        assertEquals("Not named", FindingLevel.STOP, partSignerFinding(review(true, PartSigner.UNKNOWN, PartSigner.UNKNOWN), plan)!!.level)
        assertEquals(FindingLevel.NOTE, partSignerFinding(review(false, PartSigner.UNKNOWN, PartSigner.UNKNOWN), plan)!!.level)
    }

    @Test fun aMatchingMainPartNeverSoftensAWrongPart() {
        fun titles(parts: Finding?, match: SignerMatch) = reviewFindings(FindingInput(36, 35, VersionRelationship.NEWER,
            SignerReview(SignerStatus.CONFIRMED, listOf("k"), match = match), AbiMatch.OVERLAP, emptyList(), null, null, parts = parts)).map { it.level }
        val stop = partSignerFinding(review(true, PartSigner.OTHER, PartSigner.SAME), plan)
        for (match in listOf(SignerMatch.SAME, SignerMatch.ROTATED)) {
            assertEquals(listOf(FindingLevel.STOP), titles(stop, match))
            assertEquals(listOf(FindingLevel.GOOD), titles(null, match))
        }
    }

    @Test fun choosingAWrongPartRaisesTheFinding() {
        val r = review(true, PartSigner.MISMATCH, PartSigner.MISMATCH)
        assertEquals("2 parts don't match", partSignerFinding(r, PartPlan(listOf(base, x86, arm.copy(selected = true))))!!.title)
        assertEquals("One part doesn't match", partSignerFinding(r, plan)!!.title)
    }
}
