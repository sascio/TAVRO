package com.tavro.ui.browser

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent

/**
 * Launches OAuth authorization URLs in a REAL browser surface.
 *
 * Trakt's authorization page is a modern, JS/CSS-heavy page (better-auth):
 * loading it in embedded WebViews or stripped-down in-app views renders it
 * unstyled and can break its cookie-bound request session ("This request
 * expired"). Android Custom Tabs keep the full browser engine, cookies and
 * asset loading while preserving the app-first flow; when no Custom Tabs
 * provider exists we fall back to a plain BROWSABLE VIEW intent (any external
 * browser). Third-party authentication is never embedded in a WebView.
 */
object OAuthBrowser {

    private const val TAG = "OAuthBrowser"

    /** Returns true when a browser was launched; false when none could handle it. */
    fun launch(context: android.content.Context, url: String): Boolean {
        val uri = Uri.parse(url)
        val customTabsPackage = CustomTabsClient.getPackageName(context.packageManager, null)
        return if (customTabsPackage != null) {
            val tabsIntent = CustomTabsIntent.Builder().build()
            tabsIntent.intent.setPackage(customTabsPackage)
            tabsIntent.intent.data = uri
            if (context !is Activity) {
                tabsIntent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            start(context, tabsIntent.intent)
        } else {
            val browserIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            start(context, browserIntent)
        }
    }

    private fun start(context: android.content.Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "No browser available to open authorization URL", e)
        false
    }
}
