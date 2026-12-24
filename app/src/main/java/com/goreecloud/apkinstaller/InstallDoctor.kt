package com.goreecloud.apkinstaller

/** Why Android said no, and what to try. [code] is Android's own reason, kept for support. */
internal data class FailureHelp(val title: String, val cause: String, val next: String, val code: String)

private val reasonPattern = Regex("INSTALL_(?:PARSE_)?FAILED_[A-Z_]+")

internal fun failureReason(detail: String?): String? = detail?.take(2000)?.let { reasonPattern.find(it)?.value }

/** [status] uses the PackageInstaller.STATUS_ values. They are fixed by Android's public API. */
internal fun explainFailure(status: Int, detail: String?): FailureHelp {
    val reason = failureReason(detail)
    fun help(title: String, cause: String, next: String) =
        FailureHelp(title, cause, next, listOfNotNull("Status $status", reason).joinToString(" · "))
    when (reason) {
        "INSTALL_FAILED_UPDATE_INCOMPATIBLE", "INSTALL_FAILED_SHARED_USER_INCOMPATIBLE" -> return help("Signed by someone else",
            "The app you have now was signed with a different key.",
            "Get the update from the same place as the app you have. Removing the old app first would erase its data.")
        "INSTALL_FAILED_VERSION_DOWNGRADE" -> return help("You have a newer version",
            "Android doesn't replace an app with an older version.", "Look for a newer file.")
        "INSTALL_FAILED_MISSING_SPLIT" -> return help("Part of the app is missing",
            "This app comes in several parts and at least one wasn't included.",
            "Get the complete download, which is often an APKS, XAPK or APKM file.")
        "INSTALL_FAILED_NO_MATCHING_ABIS", "INSTALL_FAILED_CPU_ABI_INCOMPATIBLE" -> return help("Made for a different processor",
            "The app's native code doesn't match this device.", "Look for a version made for your device's processor.")
        "INSTALL_FAILED_OLDER_SDK" -> return help("Needs a newer Android version",
            "The app was made for a later version of Android.", "Look for an older version of the app.")
        "INSTALL_FAILED_DEPRECATED_SDK_VERSION" -> return help("Too old for this Android version",
            "Android blocks apps built for very old versions.", "Look for a newer version of the app.")
        "INSTALL_FAILED_INSUFFICIENT_STORAGE" -> return help("Not enough space",
            "The device doesn't have enough free storage.", "Free some space, then try again.")
        "INSTALL_FAILED_VERIFICATION_FAILURE", "INSTALL_FAILED_VERIFICATION_TIMEOUT" -> return help("Blocked by a security check",
            "Android or Google Play Protect stopped the installation.",
            "Treat this as a real warning. Install the app only from a source you trust.")
        "INSTALL_PARSE_FAILED_NO_CERTIFICATES", "INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES",
        "INSTALL_FAILED_INVALID_APK", "INSTALL_PARSE_FAILED_NOT_APK", "INSTALL_PARSE_FAILED_BAD_MANIFEST" ->
            return help("The file isn't valid", "The file is damaged, or its parts don't share one valid signature.",
                "Download it again from the original source.")
        "INSTALL_FAILED_CONFLICTING_PROVIDER", "INSTALL_FAILED_DUPLICATE_PERMISSION" -> return help("Clashes with another app",
            "Another installed app already uses something this app needs.",
            "This often happens with two versions of the same app. Check which one you want to keep.")
        "INSTALL_FAILED_USER_RESTRICTED" -> return help("Not allowed on this device",
            "A device setting or administrator blocks this installation.", "Ask the person who manages the device.")
    }
    return when (status) {
        3 -> help("Installation canceled", "Nothing was changed on your device.", "Open the file again when you're ready.")
        2 -> help("Blocked by this device", "Android, a security check or an administrator stopped the installation.",
            "If a warning appeared, treat it as real.")
        5 -> help("Clashes with an app you have", "Android can't install this next to, or over, an app that's already here.",
            "Check whether the app you have came from a different source.")
        7 -> help("Doesn't work on this device", "The app isn't made for this device or Android version.",
            "Look for a version made for your device.")
        6 -> help("Not enough space", "The device doesn't have enough free storage.", "Free some space, then try again.")
        4 -> help("The file isn't valid", "Android found a problem with the file.", "Download it again from the original source.")
        8 -> help("Android took too long", "The installation didn't finish in time.", "Open the file and try again.")
        else -> help("Android couldn't install it", "Android didn't give a clear reason.",
            "Try again. If it keeps failing, report it from Settings.")
    }
}
