package com.tavro.core.debrid

import com.tavro.core.network.DohDns
import com.tavro.core.network.FORM_CONTENT_TYPE
import com.tavro.core.network.TavroHttp
import com.tavro.core.network.TavroHttpProfiles
import com.tavro.core.network.TavroHttpRequest
import com.tavro.core.network.createAndroidTavroHttp
import com.tavro.core.network.encodeFormBody
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * Networking Wave 2: transport via the TavroHttp seam, still over the
 * same DohDns-configured OkHttpClient on Android (connect 30s / read 45s
 * via TavroHttpProfiles.metadata). Form posts use the common
 * [encodeFormBody], pinned byte-for-byte against OkHttp's FormBody by
 * tests, so the wire bytes are unchanged.
 */
class RealDebridClient(
    private val http: TavroHttp = createAndroidTavroHttp(
        TavroHttpProfiles.metadata,
        DohDns.createOkHttpClient(),
    )
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun getUserInfo(apiKey: String): Result<RealDebridUser> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("Empty API key"))
        try {
            val request = TavroHttpRequest(
                method = "GET",
                url = "https://api.real-debrid.com/rest/1.0/user",
                headers = mapOf("Authorization" to "Bearer $apiKey"),
            )

            http.execute(request).let { response ->
                if (response.isSuccessful) {
                    val raw = response.bodyText()
                    val user = json.decodeFromString<RealDebridUser>(raw)
                    Result.success(user)
                } else {
                    Result.failure(IOException("Failed to fetch Real-Debrid user: HTTP ${response.statusCode}"))
                }
            }
        } catch (e: CancellationException) {
            // The seam is cancellable (OkHttp execute() was not); never
            // convert cancellation into a failure result.
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun unrestrictLink(apiKey: String, link: String): Result<RealDebridUnrestrictResponse> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("Empty API key"))
        try {
            val form = encodeFormBody(listOf("link" to link))

            val request = TavroHttpRequest(
                method = "POST",
                url = "https://api.real-debrid.com/rest/1.0/unrestrict/link",
                headers = mapOf("Authorization" to "Bearer $apiKey"),
                body = form,
                contentType = FORM_CONTENT_TYPE,
            )

            http.execute(request).let { response ->
                if (response.isSuccessful) {
                    val raw = response.bodyText()
                    val result = json.decodeFromString<RealDebridUnrestrictResponse>(raw)
                    Result.success(result)
                } else {
                    Result.failure(IOException("Real-Debrid unrestrict failed: HTTP ${response.statusCode}"))
                }
            }
        } catch (e: CancellationException) {
            // The seam is cancellable (OkHttp execute() was not); never
            // convert cancellation into a failure result.
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun unrestrictMagnet(
        apiKey: String,
        magnet: String,
        fileIdx: Int? = null,
        season: Int? = null,
        episode: Int? = null
    ): Result<RealDebridUnrestrictResponse> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("Empty API key"))
        try {
            // 1. Add magnet to Real-Debrid
            val addForm = encodeFormBody(listOf("magnet" to magnet))
            val addReq = TavroHttpRequest(
                method = "POST",
                url = "https://api.real-debrid.com/rest/1.0/torrents/addMagnet",
                headers = mapOf("Authorization" to "Bearer $apiKey"),
                body = addForm,
                contentType = FORM_CONTENT_TYPE,
            )

            val torrentId = http.execute(addReq).let { resp ->
                if (!resp.isSuccessful) return@withContext Result.failure(IOException("Real-Debrid addMagnet failed: HTTP ${resp.statusCode}"))
                val raw = resp.bodyText()
                json.decodeFromString<RealDebridAddMagnetResponse>(raw).id
            }

            // 2. Fetch torrent info to inspect files
            val preInfoReq = TavroHttpRequest(
                method = "GET",
                url = "https://api.real-debrid.com/rest/1.0/torrents/info/$torrentId",
                headers = mapOf("Authorization" to "Bearer $apiKey"),
            )

            val files = http.execute(preInfoReq).let { resp ->
                if (resp.isSuccessful) {
                    val raw = resp.bodyText()
                    try {
                        json.decodeFromString<RealDebridTorrentInfo>(raw).files
                    } catch (_: Exception) {
                        emptyList()
                    }
                } else emptyList()
            }

            // 3. Select target file by matching season/episode or fileIdx, or fallback to largest video
            val targetFileId = selectTargetFileId(files, fileIdx, season, episode)
            val filesParam = if (targetFileId != null) "$targetFileId" else "all"

            val selForm = encodeFormBody(listOf("files" to filesParam))
            val selReq = TavroHttpRequest(
                method = "POST",
                url = "https://api.real-debrid.com/rest/1.0/torrents/selectFiles/$torrentId",
                headers = mapOf("Authorization" to "Bearer $apiKey"),
                body = selForm,
                contentType = FORM_CONTENT_TYPE,
            )
            http.execute(selReq)

            // 4. Get updated torrent info to extract download links
            val infoReq = TavroHttpRequest(
                method = "GET",
                url = "https://api.real-debrid.com/rest/1.0/torrents/info/$torrentId",
                headers = mapOf("Authorization" to "Bearer $apiKey"),
            )

            val linkToUnrestrict = http.execute(infoReq).let { resp ->
                if (!resp.isSuccessful) return@withContext Result.failure(IOException("Real-Debrid torrents/info failed: HTTP ${resp.statusCode}"))
                val raw = resp.bodyText()
                val info = json.decodeFromString<RealDebridTorrentInfo>(raw)
                info.links.firstOrNull() ?: return@withContext Result.failure(IOException("No download links generated for torrent"))
            }

            // 5. Unrestrict the direct link
            unrestrictLink(apiKey, linkToUnrestrict)
        } catch (e: CancellationException) {
            // The seam is cancellable (OkHttp execute() was not); never
            // convert cancellation into a failure result.
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun selectTargetFileId(
        files: List<RealDebridTorrentFile>,
        fileIdx: Int?,
        season: Int?,
        episode: Int?
    ): Int? {
        if (files.isEmpty()) return null
        if (files.size == 1) return files[0].id

        val videoExtensions = listOf(".mp4", ".mkv", ".avi", ".webm", ".ts", ".m4v", ".mov")
        val videoFiles = files.filter { file ->
            val lower = file.path.lowercase()
            videoExtensions.any { ext -> lower.endsWith(ext) }
        }.ifEmpty { files }

        if (fileIdx != null && fileIdx >= 0) {
            val byId = files.firstOrNull { it.id == fileIdx + 1 || it.id == fileIdx }
            if (byId != null) return byId.id
            if (fileIdx in files.indices) return files[fileIdx].id
        }

        if (season != null && episode != null) {
            val patterns = listOf(
                Regex("""(?i)\bs0*${season}\s*e0*${episode}\b"""),
                Regex("""(?i)\b0*${season}x0*${episode}\b"""),
                Regex("""(?i)\b(?:season|s)[\s._-]*0*${season}[\s._-]+(?:episode|ep|e)[\s._-]*0*${episode}\b"""),
            )
            for (pattern in patterns) {
                val matched = videoFiles.filter { pattern.containsMatchIn(it.path) }
                if (matched.isNotEmpty()) return matched.maxByOrNull { it.bytes }?.id
            }
        } else if (episode != null) {
            val epPatterns = listOf(
                Regex("""(?i)(?:^|[^a-zA-Z]|[sS]\d+)[eE][pP]?\.?\s*0*${episode}(?:\D|$)"""),
                Regex("""(?i)\b(?:episode|ep)[\s._-]*0*${episode}(?:\D|$)"""),
                Regex("""(?i)(?:\bep?\.?\s*0*${episode}\b|-\s*0*${episode}\b|\b0*${episode}\s*(?:v\d)?\s*[\[\(])""")
            )
            for (pattern in epPatterns) {
                val matched = videoFiles.filter { pattern.containsMatchIn(it.path) }
                if (matched.isNotEmpty()) return matched.maxByOrNull { it.bytes }?.id
            }
        }

        return videoFiles.maxByOrNull { it.bytes }?.id
    }
}
