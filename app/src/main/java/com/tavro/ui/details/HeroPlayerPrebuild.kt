package com.tavro.ui.details

/**
 * S3 overlap holder: builds the hero player while trailer extraction is
 * still running, so player construction is no longer serial after the
 * resolved source arrives.
 *
 * Ownership is exactly-once and split at [claim]:
 * - Before claim, this holder owns the built instance. [discard]
 *   releases it (extraction failed, candidate advanced, hero left
 *   composition before a source resolved).
 * - [claim] hands the instance to the player surface, which owns it
 *   from then on and releases it on dispose, exactly as it did when it
 *   built the player itself. [discard] after claim is a no-op.
 * - A second [claim] never returns an instance that was already
 *   claimed (and may already be released by its surface); it builds a
 *   fresh one. The same applies after [discard].
 *
 * The built instance is idle until claimed: no media source, no
 * prepare, no surface, no network. Building it early therefore changes
 * no playback behaviour; it only moves construction earlier and holds
 * one idle player per mounted hero until claim or discard.
 *
 * Not thread-safe by design: hero composition, effects, and surface
 * dispose all run on the main thread, which is also the thread the
 * player must be built and released on.
 */
internal class HeroPlayerPrebuild<P>(
    private val build: () -> P,
    private val release: (P) -> Unit,
) {
    /** A claimed instance and whether it was the pre-built one. */
    internal data class Claim<P>(val player: P, val wasPrebuilt: Boolean)

    private var built: P? = null

    /** True while an unclaimed pre-built instance is being held. */
    val hasPrebuilt: Boolean get() = built != null

    /**
     * Build the idle instance now, overlapping whatever the caller is
     * waiting on (trailer extraction). Idempotent while an unclaimed
     * instance is held. A build failure leaves the holder empty, so a
     * later [prebuild] or [claim] retries instead of handing out a
     * half-built instance.
     */
    fun prebuild(): P = built ?: build().also { built = it }

    /**
     * Hand an instance to the player surface, which owns its release
     * from here. Returns the pre-built instance when one is held;
     * otherwise builds fresh (surface mounted without pre-build, or a
     * remount after a previous claim).
     */
    fun claim(): Claim<P> {
        val held = built
        return if (held != null) {
            built = null
            Claim(held, wasPrebuilt = true)
        } else {
            Claim(build(), wasPrebuilt = false)
        }
    }

    /**
     * Release the held instance if it was never claimed. Idempotent:
     * the reference is cleared before [release] runs, so even a
     * throwing release cannot cause a double-release on a later call.
     */
    fun discard() {
        val held = built ?: return
        built = null
        release(held)
    }
}
