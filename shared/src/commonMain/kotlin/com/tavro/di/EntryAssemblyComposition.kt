// TAVRO entry assembly PREP (sascio, expert CY round25). Compile UNVERIFIED.
// UNWIRED: nothing calls this. Entry install stays HELD (Android duplicate
// "tavro_settings" DataStore delegate vs :app; iOS Keychain entitlement
// gate), DI binding S6a stays held (CoreFactories loud TODOs unchanged),
// secret migration stays OFF (Android legacy = null inside the landed
// wrapper, untouched here). This file only pins the ORDER the future
// wiring slice must follow and executes its preparatory prefix.
package com.tavro.di

/** Platform whose entry order a plan describes. */
enum class EntryPlatform { ANDROID, IOS }

/**
 * One step of process entry assembly, in the only safe order.
 *
 * [BIND_DOH_DNS_TELEMETRY] is Android-only and must run before first
 * access to DohDns.sharedBaseClient / metadataClient: sharedBaseClient
 * is lazy and freezes whatever listener/interceptor is bound at first
 * access (createOkHttpClient reads the interceptor per call, so a late
 * bind would silently half-apply). It also precedes assembly/load so no
 * step that could reach a shared HTTP client runs unbound.
 * [INSTALL_APP_CONTAINER] is HELD: represented in the plan so its place
 * (after assembly, before load) is pinned, never executed here.
 * [LOAD_PREFS_AND_PROFILES] likewise stays a caller duty after install
 * (CoreLoad contract), before any UI reads preferences/profiles state.
 */
enum class EntryAssemblyStep {
    BIND_DOH_DNS_TELEMETRY,
    ASSEMBLE_APP_CONTAINER,
    INSTALL_APP_CONTAINER,
    LOAD_PREFS_AND_PROFILES,
}

/**
 * Exact entry order for [platform]. No partial or reordered plans: the
 * sequence is the contract, so validation is equality, not a subset or
 * pairwise check a future edit could quietly weaken.
 */
data class EntryAssemblyPlan(
    val platform: EntryPlatform,
    val steps: List<EntryAssemblyStep>,
) {
    /** Throws before any side effect if [steps] is not the exact order. */
    fun validate() {
        check(steps == expectedSteps(platform)) {
            "Entry assembly order for $platform must be " +
                "${expectedSteps(platform)}, was $steps"
        }
    }

    companion object {
        fun expectedSteps(platform: EntryPlatform): List<EntryAssemblyStep> =
            when (platform) {
                EntryPlatform.ANDROID -> listOf(
                    EntryAssemblyStep.BIND_DOH_DNS_TELEMETRY,
                    EntryAssemblyStep.ASSEMBLE_APP_CONTAINER,
                    EntryAssemblyStep.INSTALL_APP_CONTAINER,
                    EntryAssemblyStep.LOAD_PREFS_AND_PROFILES,
                )
                // iOS has no DohDns/BandwidthEstimator/VaultCallTelemetry
                // (androidMain only); plain TavroHttp actual stays.
                EntryPlatform.IOS -> listOf(
                    EntryAssemblyStep.ASSEMBLE_APP_CONTAINER,
                    EntryAssemblyStep.INSTALL_APP_CONTAINER,
                    EntryAssemblyStep.LOAD_PREFS_AND_PROFILES,
                )
            }

        fun android(): EntryAssemblyPlan =
            EntryAssemblyPlan(EntryPlatform.ANDROID, expectedSteps(EntryPlatform.ANDROID))

        fun ios(): EntryAssemblyPlan =
            EntryAssemblyPlan(EntryPlatform.IOS, expectedSteps(EntryPlatform.IOS))
    }
}

/**
 * Caller-resolved preparatory prefix of entry assembly: validate the
 * whole plan first (an invalid plan runs nothing), bind DohDns
 * telemetry on Android, then assemble the container and return it.
 *
 * Deliberately stops there. Installing the container and loading
 * prefs/profiles are NOT parameters, so this function cannot perform
 * the held entry install or load before it; the future wiring slice
 * does install-once then loadPrefsAndProfiles() then UI, in plan
 * order, once its gates pass. [bindTelemetry] is required on
 * Android and forbidden on iOS, checked before either lambda runs.
 * Call exactly once per process, before any shared HTTP client access;
 * a second assembled container would split named-store StateFlow state.
 */
fun <T> prepareEntryAssembly(
    plan: EntryAssemblyPlan,
    bindTelemetry: (() -> Unit)? = null,
    assembleAppContainer: () -> T,
): T {
    plan.validate()
    when (plan.platform) {
        EntryPlatform.ANDROID -> check(bindTelemetry != null) {
            "Android entry prep requires bindDohDnsTelemetry before assembly"
        }
        EntryPlatform.IOS -> check(bindTelemetry == null) {
            "iOS entry prep has no DohDns telemetry bind"
        }
    }
    bindTelemetry?.invoke()
    return assembleAppContainer()
}
