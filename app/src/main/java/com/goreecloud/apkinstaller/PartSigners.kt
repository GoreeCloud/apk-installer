package com.goreecloud.apkinstaller

/**
 * How a part compares with the main part. MISMATCH means Android refused it without saying
 * whether the signer or the signature was the reason. Unknown is never shown as a match.
 */
internal enum class PartSigner(val wrong: Boolean) { SAME(false), OTHER(true), BROKEN(true), MISMATCH(true), UNKNOWN(false) }
internal data class PartSignature(val signer: PartSigner, val certificates: List<String> = emptyList())

/** [refused] stays true when Android refused the set but the part at fault couldn't be named. */
internal data class PartSignerReview(val refused: Boolean, val parts: Map<String, PartSignature>) {
    fun of(member: String): PartSigner? = parts[member]?.signer
}

/** One file verified by itself. No certificates means Android gave no answer. */
internal data class VerifiedFile(val valid: Boolean, val certificates: List<String>)

/** Android 15 and later: compare the signers that Android verified for each file. */
internal fun compareVerifiedSigners(main: VerifiedFile, others: Map<String, VerifiedFile>): PartSignerReview {
    val parts = others.mapValues { (_, file) ->
        PartSignature(when {
            !file.valid -> PartSigner.BROKEN
            file.certificates.isEmpty() || !main.valid || main.certificates.isEmpty() -> PartSigner.UNKNOWN
            file.certificates.toSet() == main.certificates.toSet() -> PartSigner.SAME
            else -> PartSigner.OTHER
        }, file.certificates)
    }
    return PartSignerReview(parts.values.any { it.signer.wrong }, parts)
}

/** Android's answer about the main part together with some other parts. */
internal enum class SetCheck { ACCEPTED, REFUSED, UNREADABLE }

/**
 * Before Android 15: ask about all parts at once. Only when Android refuses them, ask about
 * each one with the main part to find which it is. [keepGoing] limits the time spent on that.
 */
internal fun compareSetSigners(members: List<String>, keepGoing: () -> Boolean, check: (List<String>) -> SetCheck): PartSignerReview {
    fun all(signer: PartSigner) = members.associateWith { PartSignature(signer) }
    return when (check(members)) {
        SetCheck.ACCEPTED -> PartSignerReview(false, all(PartSigner.SAME))
        SetCheck.UNREADABLE -> PartSignerReview(false, all(PartSigner.UNKNOWN))
        SetCheck.REFUSED -> PartSignerReview(true, members.associateWith { member ->
            PartSignature(if (!keepGoing()) PartSigner.UNKNOWN else when (check(listOf(member))) {
                SetCheck.ACCEPTED -> PartSigner.SAME
                SetCheck.REFUSED -> PartSigner.MISMATCH
                SetCheck.UNREADABLE -> PartSigner.UNKNOWN
            })
        })
    }
}

/** Facts about the parts' signers. Parts that will be installed matter more than the rest. */
internal fun partSignerFinding(review: PartSignerReview?, plan: PartPlan?): Finding? {
    if (review == null || plan == null) return null
    val chosen = plan.selected.filter { it.kind != PartKind.BASE }
    val wrong = chosen.filter { review.of(it.member)?.wrong == true }
    val namedElsewhere = plan.parts.any { !it.selected && review.of(it.member)?.wrong == true }
    val reasons = wrong.map { review.of(it.member) }.toSet()
    val was = if (wrong.size == 1) " was " else " were "
    return when {
        wrong.isNotEmpty() -> Finding(FindingLevel.STOP, if (wrong.size == 1) "One part doesn't match" else "${wrong.size} parts don't match",
            wrong.joinToString(", ") { partTitle(it) } + when (reasons.singleOrNull()) {
                PartSigner.OTHER -> was + "signed by someone else."
                PartSigner.BROKEN -> was + "changed or damaged after signing."
                else -> was + "signed by someone else or changed after signing."
            } + " Android refuses an app like this. Get a new copy from a source you trust.")
        review.refused && !namedElsewhere -> Finding(FindingLevel.STOP, "A part doesn't match",
            "At least one part was signed by someone else or changed after signing. Get a new copy from a source you trust.")
        review.refused -> Finding(FindingLevel.CHECK, "An unused part doesn't match",
            "A part you aren't installing was signed by someone else or changed after signing, so someone may have altered this file.")
        chosen.any { review.of(it.member) == PartSigner.UNKNOWN } -> Finding(FindingLevel.NOTE, "Signers of the parts not compared here",
            "Android didn't compare the parts of this file yet. It still does when you install.")
        else -> null
    }
}

internal fun partTitle(p: PartChoice): String = when (p.kind) {
    PartKind.BASE -> "Main app"
    PartKind.FEATURE -> "Feature: ${p.value}"
    PartKind.PROCESSOR -> "Processor: ${p.value}"
    PartKind.SCREEN -> "Screen: ${p.value}"
    PartKind.LANGUAGE -> "Language: " + java.util.Locale.forLanguageTag(p.value.orEmpty().replace('_', '-')).displayLanguage.ifEmpty { p.value.orEmpty() }
    PartKind.OTHER -> p.value ?: "Other part"
}
