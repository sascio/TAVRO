package com.tavro.core.js.network

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.function
import com.tavro.core.js.host.HostModule
import com.tavro.core.network.parsePluginUrl
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Plugin `URL` polyfill backing (`__parse_url`). Networking Wave 6:
 * parsing moved from OkHttp `HttpUrl` to the pure commonMain
 * [parsePluginUrl], so this bridge carries no OkHttp type and the
 * same parser can serve iOS. Shape is unchanged; canonicalisation
 * deltas (no IDN/punycode, no escape normalisation) are documented
 * on [parsePluginUrl].
 */
class UrlBridge : HostModule {
    override fun register(runtime: QuickJs) {
        runtime.function("__parse_url") { args: Array<Any?> ->
            val urlString = args.getOrNull(0)?.toString() ?: ""
            parseUrl(urlString)
        }
    }

    private fun parseUrl(urlString: String): String {
        val parsed = parsePluginUrl(urlString) ?: return fallbackUrlJson()
        return JsonObject(
            mapOf(
                "protocol" to JsonPrimitive(parsed.protocol),
                "host" to JsonPrimitive(parsed.host),
                "hostname" to JsonPrimitive(parsed.hostname),
                "port" to JsonPrimitive(parsed.port),
                "pathname" to JsonPrimitive(parsed.pathname),
                "search" to JsonPrimitive(parsed.search),
                "hash" to JsonPrimitive(parsed.hash)
            )
        ).toString()
    }

    private fun fallbackUrlJson(): String = JsonObject(
        mapOf(
            "protocol" to JsonPrimitive(""),
            "host" to JsonPrimitive(""),
            "hostname" to JsonPrimitive(""),
            "port" to JsonPrimitive(""),
            "pathname" to JsonPrimitive("/"),
            "search" to JsonPrimitive(""),
            "hash" to JsonPrimitive("")
        )
    ).toString()
}
