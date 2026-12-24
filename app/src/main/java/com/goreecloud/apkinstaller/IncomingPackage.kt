package com.goreecloud.apkinstaller

import android.content.Intent
import android.net.Uri
import android.os.Build

/** External entry points request inspection only; never start an installation. */
internal object IncomingPackage {
    const val APK_MIME = "application/vnd.android.package-archive"
    // Types that only app files use. Opening one says what the file is.
    private val viewTypes = setOf(APK_MIME, "application/vnd.apkm", "application/xapk-package-archive", "application/x-xapk-package-archive")
    // Sharing to this app is a clear choice, so general types that file managers use for sets are fine there.
    private val shareTypes = viewTypes + setOf("application/zip", "application/octet-stream")

    fun read(intent: Intent): Uri? {
        if (intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION == 0) return null
        val candidate = when (intent.action) {
            Intent.ACTION_VIEW -> if (intent.type in viewTypes) intent.data else null
            Intent.ACTION_SEND -> {
                if (intent.type !in shareTypes) return null
                @Suppress("DEPRECATION")
                val extra = if (Build.VERSION.SDK_INT >= 33)
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                val clip = intent.clipData
                if (clip != null && (clip.itemCount != 1 || clip.getItemAt(0).uri != extra)) return null
                extra
            }
            else -> null
        }
        return candidate?.takeIf { it.scheme == "content" && !it.authority.isNullOrBlank() }
    }
}
