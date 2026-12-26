package com.readingtogether.reader.data

import java.net.URI
import java.security.MessageDigest
import java.util.Locale

/** A public book read while no account can be verified stays device history, never another account's cache. */
internal const val UNASSIGNED_REMOTE_STATS_OWNER = "remote-unassigned"

private data class CachedReadingOwner(val endpoint: String, val account: String, val key: String?)
@Volatile private var cachedReadingOwner: CachedReadingOwner? = null
private val cloudStatsOwnerPattern = Regex("cloud-[a-f0-9]{64}")

/** Per-server/per-account boundary. No bearer token, user name or plaintext endpoint is persisted as the key.
 * The last in-memory pair avoids reparsing/hash work on every reader UI state frame. */
internal fun readingStatsOwnerKey(serverBaseUrl: String, accountId: String): String? {
    cachedReadingOwner?.takeIf { it.endpoint == serverBaseUrl && it.account == accountId }?.let { return it.key }
    val key = calculateReadingStatsOwnerKey(serverBaseUrl, accountId)
    cachedReadingOwner = CachedReadingOwner(serverBaseUrl, accountId, key)
    return key
}

private fun calculateReadingStatsOwnerKey(serverBaseUrl: String, accountId: String): String? = runCatching {
    if (accountId.isBlank()) return@runCatching null
    val uri = URI(ServerAddressPolicy.normalizeBaseUrl(serverBaseUrl))
    val scheme = uri.scheme?.lowercase(Locale.ROOT)
    val host = uri.host?.lowercase(Locale.ROOT)
    if (scheme !in setOf("http", "https") || host == null || uri.userInfo != null || uri.rawQuery != null || uri.rawFragment != null)
        return@runCatching null
    val port = if (uri.port >= 0) uri.port else if (scheme == "https") 443 else 80
    val endpoint = "$scheme://$host:$port${uri.rawPath.orEmpty().trimEnd('/')}"
    val bytes = MessageDigest.getInstance("SHA-256").digest("$endpoint\u0000$accountId".toByteArray(Charsets.UTF_8))
    "cloud-" + bytes.joinToString("") { "%02x".format(Locale.ROOT, it) }
}.getOrNull()

internal fun requireReadingStatsOwner(owner: String) {
    require(owner == UNASSIGNED_REMOTE_STATS_OWNER || cloudStatsOwnerPattern.matches(owner)) { "阅读记录账号范围无效" }
}
