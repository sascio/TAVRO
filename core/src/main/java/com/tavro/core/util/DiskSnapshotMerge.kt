package com.tavro.core.util

import java.util.concurrent.ConcurrentHashMap

/**
 * Merges a disk-cache snapshot loaded asynchronously at startup into
 * the live in-memory cache.
 *
 * Startup snapshot loading runs off the main thread (see
 * `docs/STARTUP_PERF.md`), so fresh entries can be written into
 * [target] before the snapshot arrives. Those fresh entries are newer
 * than anything on disk and must win: snapshot entries only fill keys
 * that are still absent. Returns how many entries were added.
 */
internal fun mergeSnapshotEntries(
    target: ConcurrentHashMap<String, String>,
    snapshotEntries: Map<String, String>,
): Int {
    var added = 0
    for ((key, value) in snapshotEntries) {
        if (target.putIfAbsent(key, value) == null) added++
    }
    return added
}
