package com.mg4.streams

import android.content.Context

/** SnapeOS, the head unit's home screen (a separate app), if it is installed. */
object SnapeOs {
    private const val PACKAGE = "app.mg4dash"

    /** Extra on the session's metadata: [ART_LOGO] tells SnapeOS the picture is a station logo, not a cover. */
    const val EXTRA_ART_KIND = "radiodash.art_kind"
    const val ART_LOGO = "logo"

    /** MG4Dash, which SnapeOS is built on, has the same package but no "My apps": told apart by name. */
    fun installed(context: Context): Boolean = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(PACKAGE, 0)).contains("SnapeOS", ignoreCase = true)
    }.getOrDefault(false)
}
