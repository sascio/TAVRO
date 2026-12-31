// Expert CD round20 (sascio): Help chain pure types, head 84cce23.
// Source: PR77 68c7dd0 core telemetry client file lines 15-125 verbatim
// (wire names/defaults exact); private envelopes widened to public so a
// caller-side client can decode them, and the client's ecosystem-link
// resolution extracted as EcosystemLinks.fromConfig (same https-only
// fallback rule). Network, credentials and persistence stay caller-side:
// nothing here binds identity, secrets or telemetry collection.
package com.tavro.core.telemetry

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class FeedbackKind(val wireName: String) {
    BUG("bug"),
    FEATURE("feature"),
    TICKET("ticket"),
}

@Serializable
data class FeedbackSubmitRequest(
    val kind: String,
    val title: String,
    val body: String,
    @SerialName("steps_to_reproduce") val stepsToReproduce: String? = null,
    @SerialName("contact_handle") val contactHandle: String? = null,
    val platform: String = "mobile",
    @SerialName("app_version") val appVersion: String = "",
    @SerialName("version_code") val versionCode: Int? = null,
    @SerialName("device_model") val deviceModel: String = "",
    @SerialName("android_sdk") val androidSdk: Int? = null,
    @SerialName("active_plugins") val activePlugins: List<String> = emptyList(),
    val breadcrumbs: List<String> = emptyList(),
    @SerialName("install_hash") val installHash: String = "",
)

@Serializable
data class FeedbackSubmitResponse(
    val ok: Boolean = false,
    val id: String = "",
    @SerialName("short_code") val shortCode: String = "",
    val kind: String = "",
    val status: String = "open",
    @SerialName("linked_to_account") val linkedToAccount: Boolean = false,
    val error: String? = null,
)

@Serializable
data class TicketReplyItem(
    val id: String = "",
    @SerialName("item_id") val itemId: String = "",
    @SerialName("sender_role") val senderRole: String = "admin",
    @SerialName("sender_label") val senderLabel: String = "Tavro Support",
    val message: String = "",
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class UserSupportTicket(
    val id: String = "",
    @SerialName("short_code") val shortCode: String = "",
    val kind: String = "ticket",
    val status: String = "open",
    val title: String = "",
    val body: String = "",
    @SerialName("app_version") val appVersion: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    val replies: List<TicketReplyItem> = emptyList(),
)

@Serializable
data class MyTicketsEnvelope(
    val ok: Boolean = false,
    val items: List<UserSupportTicket> = emptyList(),
    val error: String? = null,
)

@Serializable
data class TicketReplyRequest(val message: String)

@Serializable
data class TicketReplyEnvelope(
    val ok: Boolean = false,
    val reply: TicketReplyItem? = null,
    val error: String? = null,
)

@Serializable
data class EcosystemConfigEnvelope(
    val links: EcosystemLinksNode? = null,
    val community: EcosystemCommunityNode? = null,
)

@Serializable
data class EcosystemLinksNode(
    val discord: String? = null,
    val telegram: String? = null,
    val x: String? = null,
    val website: String? = null,
    @SerialName("github_profile") val githubProfile: String? = null,
)

@Serializable
data class EcosystemCommunityNode(
    val discord: String? = null,
    val telegram: String? = null,
    @SerialName("bug_report_url") val bugReportUrl: String? = null,
    @SerialName("feature_request_url") val featureRequestUrl: String? = null,
)

data class EcosystemLinks(
    val discord: String = DEFAULT_DISCORD_URL,
    val telegram: String = DEFAULT_TELEGRAM_URL,
    val githubIssues: String = DEFAULT_GITHUB_ISSUES_URL,
    val website: String = DEFAULT_WEBSITE_URL,
) {
    companion object {
        const val DEFAULT_DISCORD_URL = "https://github.com/sascio/TAVRO"
        const val DEFAULT_TELEGRAM_URL = "https://github.com/sascio/TAVRO"
        const val DEFAULT_GITHUB_ISSUES_URL = "https://github.com/sascio/TAVRO/issues/new/choose"
        const val DEFAULT_WEBSITE_URL = "https://sascio.github.io/TAVRO/"
    }
}

/** Pure form of the original client's ecosystem-config resolution. */
fun EcosystemLinks.Companion.fromConfig(config: EcosystemConfigEnvelope?): EcosystemLinks =
    EcosystemLinks(
        discord = safeHttpsUrl(config?.community?.discord ?: config?.links?.discord, EcosystemLinks.DEFAULT_DISCORD_URL),
        telegram = safeHttpsUrl(config?.community?.telegram ?: config?.links?.telegram, EcosystemLinks.DEFAULT_TELEGRAM_URL),
        githubIssues = safeHttpsUrl(config?.community?.bugReportUrl, EcosystemLinks.DEFAULT_GITHUB_ISSUES_URL),
        website = safeHttpsUrl(config?.links?.website, EcosystemLinks.DEFAULT_WEBSITE_URL),
    )

private fun safeHttpsUrl(candidate: String?, fallback: String): String {
    val trimmed = candidate?.trim().orEmpty()
    return if (trimmed.startsWith("https://")) trimmed else fallback
}
