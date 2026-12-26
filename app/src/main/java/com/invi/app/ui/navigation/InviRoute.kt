package com.invi.app.ui.navigation

object InviRoute {
    const val SPLASH = "splash"
    const val HOME = "home"
    const val CAMERA = "camera"
    const val SCANNING = "scanning"
    const val REVIEW = "review/{scanId}"
    const val DETAILS = "details/{scanId}"
    const val HISTORY = "history"
    const val SETTINGS = "settings"

    fun review(scanId: Long): String = "review/$scanId"
    fun details(scanId: Long): String = "details/$scanId"
}
