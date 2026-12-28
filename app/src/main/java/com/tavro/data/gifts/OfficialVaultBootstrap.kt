package com.tavro.data.gifts

import android.content.Context

/**
 * Reflection loader that attaches the official [com.tavro.core.gifts.SupporterVaultBridge]
 * when compiled into official release builds, while allowing open-source source trees
 * to omit the `com.tavro.official` package without compile errors.
 */
object OfficialVaultBootstrap {
    private const val OFFICIAL_BRIDGE_CLASS = "com.tavro.official.OfficialSupporterVaultBridge"

    fun registerIfPresent(context: Context) {
        runCatching {
            val bridgeClass = Class.forName(OFFICIAL_BRIDGE_CLASS)
            val registerMethod = bridgeClass.getMethod("register", Context::class.java)
            registerMethod.invoke(null, context.applicationContext)
        }
    }
}
