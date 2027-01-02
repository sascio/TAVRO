// CI round21: verbatim move from :core commonMain @cadcc6e, unwired (no call site bound yet).
package com.tavro.core.platform

/**
 * Platform logging seam for common code.
 *
 * Several core files are common-ready except for `android.util.Log` calls.
 * They will switch to this seam as they move to commonMain, so the log
 * surface is defined once here instead of per-file. No existing call site
 * uses it yet (Phase 0); behaviour of the Android app is unchanged.
 */
expect object TavroLog {
    fun d(tag: String, message: String)
    fun w(tag: String, message: String)
    fun e(tag: String, message: String, throwable: Throwable? = null)
}
