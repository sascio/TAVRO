package com.tavro.core.js.network

import android.util.Base64
import android.util.Log
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.asyncFunction
import com.tavro.core.js.PluginSecurityPolicy
import com.tavro.core.js.host.HostModule
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

private const val MAX_FETCH_HEADER_VALUE_CHARS = 8 * 1024

class FetchBridge : HostModule {
    private val json = Json { ignoreUnknownKeys = true }

    override fun register(runtime: QuickJs) {
        runtime.asyncFunction("__native_fetch") { args: Array<Any?> ->
            val url = args.getOrNull(0)?.toString() ?: ""
            val method = args.getOrNull(1)?.toString() ?: "GET"
            val headersJson = args.getOrNull(2)?.toString() ?: "{}"
            val bodyKind = args.getOrNull(3)?.toString() ?: "none"
            val body = args.getOrNull(4)?.toString() ?: ""
            val followRedirects = args.getOrNull(5) as? Boolean ?: true
            try {
                performNativeFetch(url, method, headersJson, bodyKind, body, followRedirects)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                val key = com.tavro.core.util.TmdbBridge.DEFAULT_API_KEY
                Log.e("FetchBridge", "Fetch bridge error for $method ${PluginSecurityPolicy.scrubApiKey(url, key)}")
                JsonObject(
                    mapOf(
                        "ok" to JsonPrimitive(false),
                        "status" to JsonPrimitive(0),
                        "statusText" to JsonPrimitive(
                            PluginSecurityPolicy.scrubSecretText(t.message ?: "Fetch failed", key)
                        ),
                        "url" to JsonPrimitive(PluginSecurityPolicy.scrubApiKey(url, key)),
                        "body" to JsonPrimitive(""),
                        "bodyBase64" to JsonPrimitive(""),
                        "headers" to JsonObject(emptyMap())
                    )
                ).toString()
            }
        }
    }

    internal suspend fun performNativeFetch(
        url: String,
        method: String,
        headersJson: String,
        bodyKind: String,
        body: String,
        followRedirects: Boolean
    ): String {
        // Exact-host + HTTPS decision only: a substring match would let
        // api.themoviedb.org.evil.example (or a query mentioning the host)
        // receive the host API key. See PluginSecurityPolicy.
        val apiKey = com.tavro.core.util.TmdbBridge.DEFAULT_API_KEY
        val prepared = PluginSecurityPolicy.prepareTmdbFetch(
            rawUrl = url,
            apiKey = apiKey,
            baseUrl = com.tavro.core.util.TmdbBridge.BASE_URL,
            // Legacy vault host: recognized only to route it to the
            // configured base, never as a runtime API dependency.
            extraTmdbHosts = setOf("euthopiar-vault.sehgalvansh716.workers.dev"),
        )
        val isTmdb = prepared.isTmdb
        val effectiveUrl = prepared.requestUrl

        val tmdbMatch = if (method.equals("GET", ignoreCase = true)) {
            Regex("""^https://(?:api\.themoviedb\.org|euthopiar-vault\.sehgalvansh716\.workers\.dev)/3/(movie|tv)/(\d+)(?:/(external_ids))?/?(?:\?.*)?$""", RegexOption.IGNORE_CASE).find(prepared.publicUrl)
        } else null

        val tmdbFindMatch = if (method.equals("GET", ignoreCase = true)) {
            Regex("""^https://(?:api\.themoviedb\.org|euthopiar-vault\.sehgalvansh716\.workers\.dev)/3/find/([^/?]+)/?(?:\?.*)?$""", RegexOption.IGNORE_CASE).find(prepared.publicUrl)
        } else null

        val isExternalIds = tmdbMatch?.groupValues?.getOrNull(3).equals("external_ids", ignoreCase = true)
        val hasAppendToResponse = prepared.publicUrl.contains("append_to_response=", ignoreCase = true)

        if (tmdbMatch != null && (isExternalIds || !hasAppendToResponse)) {
            val endpointType = tmdbMatch.groupValues[1].lowercase()
            val tmdbId = tmdbMatch.groupValues[2]
            val isTv = endpointType == "tv"
            val cachedJson = if (isExternalIds) {
                com.tavro.core.util.TmdbBridge.getCachedTmdbExternalIdsJson(tmdbId, isTv)
            } else {
                com.tavro.core.util.TmdbBridge.getCachedTmdbDetailsJson(tmdbId, isTv)
            }
            if (cachedJson != null) {
                val responseHeaders = mapOf(
                    "content-type" to JsonPrimitive("application/json;charset=utf-8"),
                    "cache-control" to JsonPrimitive("public, max-age=86400")
                )
                return JsonObject(
                    mapOf(
                        "ok" to JsonPrimitive(true),
                        "status" to JsonPrimitive(200),
                        "url" to JsonPrimitive(prepared.publicUrl),
                        "statusText" to JsonPrimitive("OK"),
                        "body" to JsonPrimitive(cachedJson),
                        "bodyBase64" to JsonPrimitive(encodeBase64(cachedJson.toByteArray(Charsets.UTF_8))),
                        "headers" to JsonObject(responseHeaders)
                    )
                ).toString()
            }
        }

        val headers = parseHeaders(headersJson).toMutableMap()
        if (headers.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
            headers["User-Agent"] = com.tavro.core.util.TmdbBridge.DEFAULT_USER_AGENT
        }
        if (isTmdb && com.tavro.core.network.VaultCallTelemetry.enabled) {
            headers["X-Euth-Source"] = "js_plugin"
        }

        val response = httpRequestRaw(
            method = method,
            url = effectiveUrl,
            headers = headers,
            body = if (bodyKind == "text") body else "",
            followRedirects = followRedirects,
            bodyBytes = decodeBinaryBody(bodyKind, body),
            // TMDB requests carry the host key: redirects must stay HTTPS
            // and must not carry the key to a different host.
            httpsOnly = isTmdb,
        )

        if (isTmdb && response.status in 200..299 && response.body.isNotBlank()) {
            if (tmdbMatch != null) {
                val endpointType = tmdbMatch.groupValues[1].lowercase()
                val tmdbId = tmdbMatch.groupValues[2]
                val isTv = endpointType == "tv"
                if (isExternalIds) {
                    com.tavro.core.util.TmdbBridge.cacheTmdbExternalIdsJson(endpointType, tmdbId, response.body)
                } else {
                    com.tavro.core.util.TmdbBridge.cacheTmdbDetailsJson(endpointType, tmdbId, response.body)
                }
                try {
                    val root = org.json.JSONObject(response.body)
                    val imdbId = root.optString("imdb_id").takeIf { it.startsWith("tt") }
                        ?: root.optJSONObject("external_ids")?.optString("imdb_id")?.takeIf { it.startsWith("tt") }
                    if (imdbId != null) {
                        com.tavro.core.util.TmdbBridge.recordIdMapping(tmdbId, imdbId, isTv)
                    }
                    val extObj = root.optJSONObject("external_ids")
                    if (extObj != null) {
                        com.tavro.core.util.TmdbBridge.cacheTmdbExternalIdsJson(endpointType, tmdbId, extObj.toString())
                    }
                } catch (_: Exception) {}
            } else if (tmdbFindMatch != null) {
                try {
                    val findTarget = tmdbFindMatch.groupValues[1]
                    val root = org.json.JSONObject(response.body)
                    val movieResults = root.optJSONArray("movie_results")
                    val tvResults = root.optJSONArray("tv_results")
                    val firstMovieId = movieResults?.optJSONObject(0)?.optInt("id")?.toString()?.takeIf { it != "0" }
                    val firstTvId = tvResults?.optJSONObject(0)?.optInt("id")?.toString()?.takeIf { it != "0" }
                    if (firstMovieId != null && findTarget.startsWith("tt")) {
                        com.tavro.core.util.TmdbBridge.recordIdMapping(firstMovieId, findTarget, false)
                    }
                    if (firstTvId != null && findTarget.startsWith("tt")) {
                        com.tavro.core.util.TmdbBridge.recordIdMapping(firstTvId, findTarget, true)
                    }
                } catch (_: Exception) {}
            }
        }

        // Nothing plugin-visible may carry the host key: scrub the final
        // URL, status text, headers (e.g. Location), and body. If the body
        // changed under scrubbing, re-encode it so bodyBase64 cannot leak
        // the original either.
        val scrubbedBody = PluginSecurityPolicy.scrubSecretText(response.body, apiKey)
        val scrubbedBytes = if (scrubbedBody == response.body) {
            response.bodyBytes
        } else {
            scrubbedBody.toByteArray(Charsets.UTF_8)
        }
        val responseHeaders = response.headers.mapKeys { (key, _) -> key.lowercase() }
            .mapValues { (_, value) ->
                truncateString(PluginSecurityPolicy.scrubSecretText(value, apiKey), MAX_FETCH_HEADER_VALUE_CHARS)
            }
        val result = JsonObject(
            mapOf(
                "ok" to JsonPrimitive(response.status in 200..299),
                "status" to JsonPrimitive(response.status),
                "url" to JsonPrimitive(PluginSecurityPolicy.scrubApiKey(response.url, apiKey)),
                "statusText" to JsonPrimitive(PluginSecurityPolicy.scrubSecretText(response.statusText, apiKey)),
                "body" to JsonPrimitive(scrubbedBody),
                "bodyBase64" to JsonPrimitive(encodeBase64(scrubbedBytes)),
                "headers" to JsonObject(responseHeaders.mapValues { JsonPrimitive(it.value) })
            )
        )
        return result.toString()
    }

    private fun decodeBinaryBody(bodyKind: String, body: String): ByteArray? = when (bodyKind) {
        "base64" -> try {
            Base64.decode(body, Base64.DEFAULT)
        } catch (_: Throwable) {
            runCatching { java.util.Base64.getDecoder().decode(body) }.getOrNull()
        }
        "none", "text" -> null
        else -> null
    }

    private fun encodeBase64(bytes: ByteArray): String = try {
        Base64.encodeToString(bytes, Base64.NO_WRAP)
    } catch (_: Throwable) {
        java.util.Base64.getEncoder().encodeToString(bytes)
    }

    private fun parseHeaders(headersJson: String): Map<String, String> {
        return runCatching {
            val element = json.parseToJsonElement(headersJson) as? JsonObject ?: return emptyMap()
            element.mapNotNull { (key, value) ->
                val str = value.jsonPrimitive.contentOrNull ?: return@mapNotNull null
                key to str
            }.toMap()
        }.getOrElse { emptyMap() }
    }

    private fun truncateString(value: String, maxChars: Int): String {
        return if (value.length <= maxChars) value else value.take(maxChars) + "\n...[truncated]"
    }
}
