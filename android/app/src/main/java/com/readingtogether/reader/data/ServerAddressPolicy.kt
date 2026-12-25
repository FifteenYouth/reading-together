package com.readingtogether.reader.data

/** Store the active endpoint and session as one account boundary; probes do not participate. */
internal object ServerAddressPolicy {
    fun normalizeBaseUrl(raw: String): String {
        var s = raw.trim().trimEnd('/')
        if (s.isNotEmpty() && !s.startsWith("http://", true) && !s.startsWith("https://", true)) {
            s = "http://$s"
        }
        return s
    }

    /** Apply origin comparison to resolved URLs, including scheme and effective port. */
    fun isSameOrigin(base: String, target: String): Boolean {
        fun origin(value: String): Triple<String, String, Int>? = runCatching {
            val uri = java.net.URI(value)
            val scheme = uri.scheme?.lowercase(java.util.Locale.ROOT)
            if (scheme != "https" && scheme != "http") return@runCatching null
            if (uri.userInfo != null) return@runCatching null
            val host = uri.host?.lowercase(java.util.Locale.ROOT) ?: return@runCatching null
            Triple(scheme, host, if (uri.port >= 0) uri.port else if (scheme == "https") 443 else 80)
        }.getOrNull()
        val expected = origin(base) ?: return false
        return expected == origin(target)
    }

    fun canSaveAddress(currentBase: String?, hasSession: Boolean, candidateBase: String): Boolean =
        !hasSession || normalizeBaseUrl(currentBase.orEmpty()) == normalizeBaseUrl(candidateBase)
}
