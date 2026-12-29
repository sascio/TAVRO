package com.tavro.core.platform

/**
 * Wall-clock seam for common code that used `System.currentTimeMillis()`
 * inline (Supabase cloud model timestamp defaults). The Android actual
 * is the exact JDK call, so Android behaviour is unchanged; the iOS
 * actual reads the same wall clock through Foundation and is
 * compile-checked once the macOS workflow covers `:core`.
 */

/** Current wall-clock time in milliseconds since the Unix epoch. */
internal expect fun currentTimeMillis(): Long
