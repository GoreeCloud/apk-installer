package com.goreecloud.apkinstaller

/**
 * Plain words for a requested permission. [sensitive] permissions reach personal
 * data or sensors. [special] ones reach other apps or the whole device.
 */
internal data class PermissionWords(val title: String, val sensitive: Boolean, val special: Boolean = false)

private fun ask(title: String) = PermissionWords(title, sensitive = true)
private fun power(title: String) = PermissionWords(title, sensitive = true, special = true)
private fun plain(title: String) = PermissionWords(title, sensitive = false)

private val words: Map<String, PermissionWords> = mapOf(
    "CAMERA" to ask("Use the camera"),
    "RECORD_AUDIO" to ask("Record sound"),
    "ACCESS_FINE_LOCATION" to ask("See your exact location"),
    "ACCESS_COARSE_LOCATION" to ask("See your approximate location"),
    "ACCESS_BACKGROUND_LOCATION" to ask("See your location when the app is closed"),
    "READ_CONTACTS" to ask("Read your contacts"),
    "WRITE_CONTACTS" to ask("Change your contacts"),
    "GET_ACCOUNTS" to ask("See the accounts on this device"),
    "READ_CALENDAR" to ask("Read your calendar"),
    "WRITE_CALENDAR" to ask("Change your calendar"),
    "READ_SMS" to ask("Read your text messages"),
    "RECEIVE_SMS" to ask("Receive your text messages"),
    "RECEIVE_MMS" to ask("Receive your picture messages"),
    "SEND_SMS" to ask("Send text messages, which can cost money"),
    "READ_CALL_LOG" to ask("Read your call history"),
    "WRITE_CALL_LOG" to ask("Change your call history"),
    "CALL_PHONE" to ask("Make calls without asking you"),
    "ANSWER_PHONE_CALLS" to ask("Answer calls"),
    "READ_PHONE_STATE" to ask("Read phone status"),
    "READ_PHONE_NUMBERS" to ask("Read your phone number"),
    "BODY_SENSORS" to ask("Read body sensors, such as heart rate"),
    "ACTIVITY_RECOGNITION" to ask("Recognize physical activity"),
    "READ_EXTERNAL_STORAGE" to ask("Read shared files"),
    "WRITE_EXTERNAL_STORAGE" to ask("Change shared files"),
    "READ_MEDIA_IMAGES" to ask("See your photos"),
    "READ_MEDIA_VIDEO" to ask("See your videos"),
    "READ_MEDIA_AUDIO" to ask("Read your music and audio"),
    "READ_MEDIA_VISUAL_USER_SELECTED" to ask("See the photos you choose"),
    "ACCESS_MEDIA_LOCATION" to ask("See where your photos were taken"),
    "BLUETOOTH_SCAN" to ask("Find nearby Bluetooth devices"),
    "BLUETOOTH_CONNECT" to ask("Connect to paired Bluetooth devices"),
    "BLUETOOTH_ADVERTISE" to ask("Make this device visible over Bluetooth"),
    "NEARBY_WIFI_DEVICES" to ask("Find nearby Wi-Fi devices"),
    "POST_NOTIFICATIONS" to ask("Send notifications"),
    "SYSTEM_ALERT_WINDOW" to power("Draw over other apps"),
    "MANAGE_EXTERNAL_STORAGE" to power("Read and change all shared files"),
    "REQUEST_INSTALL_PACKAGES" to power("Install other apps"),
    "REQUEST_DELETE_PACKAGES" to power("Ask to remove other apps"),
    "QUERY_ALL_PACKAGES" to power("See every app on this device"),
    "PACKAGE_USAGE_STATS" to power("See which apps you use"),
    "WRITE_SETTINGS" to power("Change system settings"),
    "BIND_ACCESSIBILITY_SERVICE" to power("Read and control the screen"),
    "BIND_DEVICE_ADMIN" to power("Manage this device"),
    "BIND_NOTIFICATION_LISTENER_SERVICE" to power("Read your notifications"),
    "INTERNET" to plain("Use the internet"),
    "ACCESS_NETWORK_STATE" to plain("See network connections"),
    "ACCESS_WIFI_STATE" to plain("See Wi-Fi connections"),
    "CHANGE_WIFI_STATE" to plain("Turn Wi-Fi on and off"),
    "CHANGE_NETWORK_STATE" to plain("Change network connections"),
    "BLUETOOTH" to plain("Use Bluetooth"),
    "BLUETOOTH_ADMIN" to plain("Change Bluetooth settings"),
    "NFC" to plain("Use NFC"),
    "VIBRATE" to plain("Vibrate"),
    "WAKE_LOCK" to plain("Keep the device awake"),
    "RECEIVE_BOOT_COMPLETED" to plain("Start when the device starts"),
    "FOREGROUND_SERVICE" to plain("Keep running with a notification"),
    "SCHEDULE_EXACT_ALARM" to plain("Set exact alarms"),
    "USE_EXACT_ALARM" to plain("Set exact alarms"),
    "USE_BIOMETRIC" to plain("Use your fingerprint or face to unlock"),
    "USE_FINGERPRINT" to plain("Use your fingerprint to unlock"),
    "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" to plain("Ask to run without battery limits"),
    "USE_FULL_SCREEN_INTENT" to plain("Show full-screen alerts"),
    "DOWNLOAD_WITHOUT_NOTIFICATION" to plain("Download without a notification")
)

private const val ANDROID_PREFIX = "android.permission."

/** Null when the app has no plain words for this permission. The name itself is always shown. */
internal fun describePermission(name: String): PermissionWords? {
    if (!name.startsWith(ANDROID_PREFIX)) return null
    val key = name.removePrefix(ANDROID_PREFIX)
    return words[key] ?: if (key.startsWith("FOREGROUND_SERVICE_")) words["FOREGROUND_SERVICE"] else null
}
