// CI round21: verbatim move from :core androidMain @cadcc6e, unwired.
package com.tavro.core.platform

import android.util.Log

actual object TavroLog {
    actual fun d(tag: String, message: String) {
        Log.d(tag, message)
    }

    actual fun w(tag: String, message: String) {
        Log.w(tag, message)
    }

    actual fun e(tag: String, message: String, throwable: Throwable?) {
        Log.e(tag, message, throwable)
    }
}
