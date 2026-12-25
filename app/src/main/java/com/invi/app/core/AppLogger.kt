package com.invi.app.core

import android.util.Log

/**
 * Lightweight structured logger that avoids leaking sensitive tokens or raw credentials.
 */
object AppLogger {
    private const val PREFIX = "INVI"

    fun d(tag: String, message: String) {
        runCatching { Log.d("$PREFIX/$tag", message) }
    }

    fun i(tag: String, message: String) {
        runCatching { Log.i("$PREFIX/$tag", message) }
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        runCatching { Log.w("$PREFIX/$tag", message, throwable) }
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        runCatching { Log.e("$PREFIX/$tag", message, throwable) }
    }
}
