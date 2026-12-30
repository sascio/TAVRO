// TAVRO DI Step 2, Slice B — profile/session scope (LOCAL staging, sascio).
// Compile/device UNVERIFIED.
package com.tavro.di

/**
 * Factories for per-profile services. Kept as injected lambdas (not concrete
 * core impls) so the V1/V2 fork decision does not touch DI. Each factory
 * receives the session so services can reach app singletons via [SessionContainer.app]
 * and sibling session services without a service locator.
 *
 * TODO(combine): replace `Any` placeholders with the real per-profile service
 * types once core widening lands (library/downloads/sync session handles).
 * `Any` here is deliberate: inventing core types in the DI slice caused the
 * V1/V2 fork; DI must not repeat it.
 */
class SessionFactories(
    val librarySession: (SessionContainer) -> Any = { TODO("bind at combine: library session") },
    val downloadSession: (SessionContainer) -> Any = { TODO("bind at combine: download session") },
    val syncSession: (SessionContainer) -> Any = { TODO("bind at combine: sync session") },
)

/**
 * One active profile's scope. Created/closed only via [AppContainer.session] /
 * [AppContainer.clearSession]. Lazy values are created on first use and dropped
 * on [close]; [onClose] hooks run in reverse registration order (e.g. cancel
 * sync, flush download state).
 *
 * TODO(combine): confirm close semantics for in-flight downloads/sync with
 * core owner — close() must not kill a download the user expects to continue
 * across profile switch if Android behaviour keeps it running.
 */
class SessionContainer internal constructor(
    val profileId: String,
    val app: AppContainer,
    private val factories: SessionFactories,
) {
    var isClosed: Boolean = false
        private set

    private val closeHooks = mutableListOf<() -> Unit>()

    val librarySession: Any by lazy { checkOpen(); factories.librarySession(this) }
    val downloadSession: Any by lazy { checkOpen(); factories.downloadSession(this) }
    val syncSession: Any by lazy { checkOpen(); factories.syncSession(this) }

    /** Register cleanup; runs on [close], reverse order. No-op if already closed. */
    fun onClose(hook: () -> Unit) {
        if (!isClosed) closeHooks += hook
    }

    fun close() {
        if (isClosed) return
        isClosed = true
        closeHooks.asReversed().forEach { runCatching { it() } }
        closeHooks.clear()
    }

    private fun checkOpen() =
        check(!isClosed) { "SessionContainer($profileId) used after close()" }
}
