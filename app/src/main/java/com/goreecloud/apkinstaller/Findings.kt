package com.goreecloud.apkinstaller

internal enum class SignerStatus { CONFIRMED, REFUSED, UNAVAILABLE }
internal enum class SignerMatch { SAME, ROTATED, DIFFERENT, UNKNOWN }

/** Android's own signature check on the staged file. It identifies a key, not a trustworthy publisher. */
internal data class SignerReview(
    val status: SignerStatus = SignerStatus.UNAVAILABLE,
    val certificates: List<String> = emptyList(),
    val name: String? = null,
    val match: SignerMatch = SignerMatch.UNKNOWN,
    val developmentKey: Boolean = false
)

internal data class PackageContents(
    val activities: Int, val services: Int, val receivers: Int, val providers: Int, val exported: Int,
    val debuggable: Boolean, val clearText: Boolean
)

/** Ordered from most to least urgent. */
internal enum class FindingLevel { STOP, CHECK, NOTE, GOOD }
internal data class Finding(val level: FindingLevel, val title: String, val detail: String)

internal data class FindingInput(
    val deviceSdk: Int,
    val targetSdk: Int,
    val version: VersionRelationship,
    val signer: SignerReview,
    val abi: AbiMatch,
    val permissions: List<String>?,
    val changes: PermissionChanges?,
    val contents: PackageContents?,
    val missingParts: List<String> = emptyList(),
    val extraDataFiles: Int = 0,
    val parts: Finding? = null
)

/** Oldest target Android will install without a developer override. */
internal fun lowestAllowedTarget(deviceSdk: Int): Int = when {
    deviceSdk >= 35 -> 24
    deviceSdk == 34 -> 23
    else -> 1
}

/**
 * Facts worth a decision, in plain words. An empty list means none of these checks
 * stood out. It never means that the app is safe.
 */
internal fun reviewFindings(i: FindingInput): List<Finding> {
    val out = mutableListOf<Finding>()
    fun add(level: FindingLevel, title: String, detail: String) { out.add(Finding(level, title, detail)) }

    if (i.missingParts.isNotEmpty()) add(FindingLevel.STOP, "Part of the app is missing",
        "This file doesn't include " + i.missingParts.joinToString(" or ") + ". Get the complete download, which is often an APKS, XAPK or APKM file.")
    when (i.signer.status) {
        SignerStatus.REFUSED -> add(FindingLevel.STOP, "The signature isn't valid",
            "Android could not confirm this file's signature. It may be damaged or changed since it was signed.")
        SignerStatus.UNAVAILABLE -> add(FindingLevel.NOTE, "Signature not checked here",
            "Android didn't share signer details for this file. It still checks the signature when you install.")
        SignerStatus.CONFIRMED -> Unit
    }
    i.parts?.let(out::add)
    // Good news about the main part must not soften a warning about another part.
    val wrongPart = i.parts?.level == FindingLevel.STOP
    when (i.signer.match) {
        SignerMatch.DIFFERENT -> add(FindingLevel.STOP, "Signed by someone else",
            "The app you have now was signed with a different key. Android refuses this kind of update. If you didn't expect it, don't install the file.")
        SignerMatch.SAME -> if (!wrongPart) add(FindingLevel.GOOD, "Same signer as the app you have",
            "This update was signed with the same key as the installed app.")
        SignerMatch.ROTATED -> if (!wrongPart) add(FindingLevel.GOOD, "Signer changed with proof",
            "The new key is linked to the installed app's key, so Android accepts the update.")
        SignerMatch.UNKNOWN -> Unit
    }
    if (i.targetSdk < lowestAllowedTarget(i.deviceSdk)) add(FindingLevel.STOP, "Too old for this Android version",
        "The app was built for Android versions that yours no longer accepts.")
    if (i.abi == AbiMatch.NO_OVERLAP) add(FindingLevel.STOP, "Made for a different processor",
        "The app's native code doesn't match this device, so Android will probably refuse it.")
    if (i.version == VersionRelationship.OLDER) add(FindingLevel.STOP, "Older than the version you have",
        "Android normally refuses to go back to an older version. Removing the current app first would erase its data.")

    if (i.targetSdk in 1..22 && i.targetSdk >= lowestAllowedTarget(i.deviceSdk)) add(FindingLevel.CHECK, "Gets its permissions at install",
        "This app is so old that Android doesn't ask you about each permission later.")
    if (i.contents?.debuggable == true) add(FindingLevel.CHECK, "Debug version",
        "Other tools can read this app's private data while it runs. Debug versions are meant for developers.")
    else if (i.signer.developmentKey) add(FindingLevel.CHECK, "Signed with a development key",
        "Finished apps are normally signed with their publisher's own key.")
    val special = i.permissions.orEmpty().mapNotNull(::describePermission).filter { it.special }.distinctBy { it.title }
    if (special.isNotEmpty()) add(FindingLevel.CHECK, "Asks for powerful access",
        special.joinToString("; ") { it.title } + ". Allow only what the app needs for its purpose.")
    val added = i.changes?.added.orEmpty().mapNotNull(::describePermission).filter { it.sensitive }.distinctBy { it.title }
    if (added.isNotEmpty()) add(FindingLevel.CHECK, "Wants more than before",
        "New in this version: " + added.joinToString("; ") { it.title } + ".")
    if (i.extraDataFiles > 0) add(FindingLevel.CHECK, "Extra game data isn't installed",
        "This file includes separate data files that APK Installer can't copy. The app may download them itself or not start.")

    if (i.version == VersionRelationship.SAME) add(FindingLevel.NOTE, "Same version as you have",
        "Installing it again replaces the app and keeps its data.")
    if (i.contents?.clearText == true) add(FindingLevel.NOTE, "May use unencrypted connections",
        "The app allows itself to connect without encryption.")
    return out.sortedBy { it.level.ordinal }
}

internal data class ReviewHeadline(val level: FindingLevel, val text: String)

internal fun headline(findings: List<Finding>): ReviewHeadline {
    val stops = findings.count { it.level == FindingLevel.STOP }
    val checks = findings.count { it.level == FindingLevel.CHECK }
    return when {
        stops > 0 -> ReviewHeadline(FindingLevel.STOP, "Android will probably refuse this")
        checks == 1 -> ReviewHeadline(FindingLevel.CHECK, "1 thing to check")
        checks > 1 -> ReviewHeadline(FindingLevel.CHECK, "$checks things to check")
        else -> ReviewHeadline(FindingLevel.GOOD, "Nothing unusual found")
    }
}
