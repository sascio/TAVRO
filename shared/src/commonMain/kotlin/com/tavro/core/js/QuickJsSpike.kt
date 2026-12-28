package com.tavro.core.js

import com.dokar.quickjs.quickJs
import kotlinx.coroutines.Dispatchers

/**
 * Spike only: the smallest possible QuickJS usage in common code.
 *
 * Question being answered: does quickjs-kt compile (and run in the iOS
 * simulator test) for iosArm64/iosSimulatorArm64 with the project's current
 * Kotlin version, before any toolchain upgrade? This is not the plugin
 * engine port; that stays post-MVP.
 */
suspend fun evaluateQuickJsSpikeExpression(): String =
    quickJs(Dispatchers.Default) {
        evaluate<String>("String(1 + 2)")
    }
