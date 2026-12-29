package com.tavro.core.platform

import kotlinx.coroutines.CoroutineDispatcher

/**
 * IO dispatcher seam for common code that used `Dispatchers.IO`
 * inline (the parallel engine). The Android actual is the exact
 * `Dispatchers.IO`, so Android behaviour is unchanged; the iOS
 * actual is `Dispatchers.Default`, whose pool runs the same
 * suspending network work without a dedicated IO pool. Compile-
 * checked for iOS once the macOS workflow covers `:core`.
 */
internal expect val ioDispatcher: CoroutineDispatcher
