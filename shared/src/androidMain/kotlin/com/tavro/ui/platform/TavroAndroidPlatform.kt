// TAVRO androidMain only. Non-composable expect actuals have no Context
// parameter, so the app shell registers it once at startup:
//   Application.onCreate / MainActivity.onCreate:
//     TavroAndroidPlatform.init(applicationContext, this)
// Actuals fail soft (default/false/null) before init instead of crashing.
package com.tavro.ui.platform

import android.app.Activity
import android.content.Context
import java.lang.ref.WeakReference

object TavroAndroidPlatform {
    @Volatile
    var appContext: Context? = null
        private set

    @Volatile
    private var activityRef: WeakReference<Activity>? = null

    val activity: Activity? get() = activityRef?.get()

    fun init(context: Context, activity: Activity? = null) {
        appContext = context.applicationContext
        if (activity != null) activityRef = WeakReference(activity)
    }

    fun clearActivity(activity: Activity) {
        if (activityRef?.get() === activity) activityRef = null
    }
}
