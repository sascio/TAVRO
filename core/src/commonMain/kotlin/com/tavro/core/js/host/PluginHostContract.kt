package com.tavro.core.js.host

/**
 * Wave 11 (plugin-runtime preparation): the pinned JS host contract.
 *
 * This is a pure pin, deliberately not wired to anything yet. The
 * plugin-runtime wave itself is gated on integration (the networking
 * waves and the Security queue landing first), so this wave does not
 * restructure `HostApi` / `UniversalPlugin` / `HostFunctions`. What it
 * does is freeze, in common code, the exact surface that wave must
 * preserve — and the exact surface it must not resurrect — so the
 * restructure can be checked against a written contract instead of
 * memory.
 *
 * Two halves:
 *  - Surviving surface: host function names, console methods, browser
 *    resolve payload/result keys and defaults, exactly as
 *    `HostFunctions` and the `JsBindings` browser polyfill behave
 *    today. Plugin scripts in the wild call these by name; renaming
 *    or re-defaulting any of them is a behaviour change.
 *  - Removed surface: the key host functions and key globals that the
 *    Security queue (PR #44) removes. They are pinned here as
 *    forbidden so the plugin-runtime wave, which touches the same
 *    files, cannot accidentally reintroduce them. On integration the
 *    Security form of `JsBindings`/`HostFunctions` wins; this pin
 *    must then still hold, and the hash pin updates in that change.
 *
 * The target `HostApi` shape is pinned as property names only. The
 * common interface itself is not declared here because two of its
 * types are not in commonMain in this stack yet (`BrowserResolver`
 * graduates with the core-conversion batches, and the models behind
 * `UniversalPlugin` likewise); declaring a parallel interface now
 * would create a second, drifting copy. The seam design that
 * produces the real interface is recorded in the Developer plan
 * (section 19): common `HostApi` exposes only `browserResolver`,
 * `http` (the `TavroHttp` seam replacing `okHttpClient`) and
 * `defaultUserAgent`; the three concrete clients
 * (`tmdbBridge`/`subDlClient`/`aniSkipClient`, which have zero
 * consumers in tree today) either drop or move to an Android-only
 * extension interface — never into the common signature.
 */
object PluginHostContract {

    /** Host functions that survive the plugin-runtime wave, in registration order. */
    val survivingHostFunctions: List<String> = listOf(
        "__plugin_sleep",
        "__get_scraper_id",
        "__get_scraper_settings",
        "__get_call_args",
        "__capture_result",
        "__host_browser_resolve",
    )

    /** `console.*` methods registered by the host, in registration order. */
    val consoleMethods: List<String> = listOf("log", "error", "warn", "info", "debug")

    /**
     * Host functions the Security queue removes. The plugin-runtime
     * wave must not re-register these under any name that hands a
     * plugin script a host credential.
     */
    val hostFunctionsRemovedBySecurity: List<String> = listOf(
        "__get_tmdb_api_key",
        "__get_freekz_key_token",
    )

    /** JS globals the Security queue removes from the bindings bundle. */
    val jsGlobalsRemovedBySecurity: List<String> = listOf(
        "TMDB_API_KEY",
        "FREEKZ_KEY_TOKEN",
    )

    /** JS globals the bindings bundle sets from surviving host functions. */
    val survivingJsGlobals: List<String> = listOf(
        "SCRAPER_ID",
        "SCRAPER_SETTINGS",
        "__CALL_ARGS__",
    )

    /** `__plugin_sleep` clamp: delays are coerced into `0..MAX_PLUGIN_TIMER_DELAY_MS`. */
    const val MAX_PLUGIN_TIMER_DELAY_MS: Long = 60_000L

    // -- Browser resolve (`__host_browser_resolve`) --------------------
    // Request payload keys, in the order the JsBindings polyfill sends
    // them. HostFunctions reads the same keys; a rename on either side
    // silently drops the option, so both sides pin to this list.

    val browserResolveRequestKeys: List<String> = listOf(
        "url",
        "headers",
        "userAgent",
        "timeoutMs",
        "waitForSelector",
        "waitForText",
        "evaluateJsAfterLoad",
        "urlSniffRegex",
        "stopOnFirstMediaMatch",
        "extraDelayAfterLoadMs",
        "autoClickPlaySelectors",
        "autoClickServers",
    )

    /** `Browser.resolve` defaults (host side and polyfill side agree). */
    const val BROWSER_RESOLVE_DEFAULT_TIMEOUT_MS: Long = 20_000L
    const val BROWSER_RESOLVE_DEFAULT_STOP_ON_FIRST_MEDIA_MATCH: Boolean = false
    const val BROWSER_RESOLVE_DEFAULT_EXTRA_DELAY_AFTER_LOAD_MS: Long = 0L
    const val BROWSER_RESOLVE_DEFAULT_AUTO_CLICK_PLAY_SELECTORS: Boolean = true
    const val BROWSER_RESOLVE_DEFAULT_AUTO_CLICK_SERVERS: Boolean = false

    /**
     * `Browser.sniffMedia` defaults deliberately differ from
     * `Browser.resolve`: shorter timeout, stop on first media, and a
     * settle delay. Pinned separately so a future "unify the
     * defaults" cleanup cannot flatten them by accident.
     */
    const val BROWSER_SNIFF_MEDIA_DEFAULT_TIMEOUT_MS: Long = 15_000L
    const val BROWSER_SNIFF_MEDIA_DEFAULT_STOP_ON_FIRST_MEDIA_MATCH: Boolean = true
    const val BROWSER_SNIFF_MEDIA_DEFAULT_EXTRA_DELAY_AFTER_LOAD_MS: Long = 4_000L

    /** Result keys always present on a successful resolve, in emission order. */
    val browserResolveResultKeys: List<String> = listOf(
        "finalUrl",
        "html",
        "cookieString",
        "cookies",
        "userAgent",
        "sniffedUrls",
        "sniffedMedia",
        "sniffedSubtitles",
    )

    /** Result key present only when the page evaluation produced a value. */
    const val BROWSER_RESOLVE_OPTIONAL_RESULT_KEY: String = "jsResult"

    val sniffedMediaKeys: List<String> = listOf("url", "headers", "mimeType", "isSubtitles")

    val sniffedSubtitleKeys: List<String> = listOf("url", "lang", "name")

    /**
     * Error shape when no browser resolver is available (today: the
     * headless resolver was never pre-created; after the provider
     * seam: no provider registered, e.g. a platform without a web
     * engine). Note it is narrower than the resolve-failure shape
     * below — that asymmetry is current behaviour, pinned as-is;
     * widening it is a deliberate change, not a drive-by.
     */
    val browserResolveUnavailableErrorKeys: List<String> = listOf(
        "error",
        "sniffedUrls",
        "sniffedMedia",
    )

    /** Error shape when the resolver ran and threw, in emission order. */
    val browserResolveFailureErrorKeys: List<String> = listOf(
        "error",
        "finalUrl",
        "html",
        "cookieString",
        "cookies",
        "userAgent",
        "sniffedUrls",
        "sniffedMedia",
        "sniffedSubtitles",
    )

    // -- Target HostApi shape (names only; see class doc) --------------

    /** Properties the common `HostApi` will expose. Platform types: zero. */
    val targetHostApiProperties: List<String> = listOf(
        "browserResolver",
        "http",
        "defaultUserAgent",
    )

    /**
     * Current `HostApi` properties that must not enter the common
     * signature: one direct OkHttp leak (`okHttpClient`, replaced by
     * `http`) and three concrete Android-side clients with zero
     * in-tree consumers today.
     */
    val legacyHostApiProperties: List<String> = listOf(
        "okHttpClient",
        "tmdbBridge",
        "subDlClient",
        "aniSkipClient",
    )

    fun isSurvivingHostFunction(name: String): Boolean = name in survivingHostFunctions

    fun isRemovedBySecurity(name: String): Boolean =
        name in hostFunctionsRemovedBySecurity || name in jsGlobalsRemovedBySecurity
}
