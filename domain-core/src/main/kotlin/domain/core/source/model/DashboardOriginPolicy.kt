package domain.core.source.model

import java.net.URI

/**
 * Initial TV-local policy: only canonical private IPv4 addresses are accepted.
 * No DNS resolution, userinfo, public hosts, alternate origins or non-HTTP schemes.
 * Not a network firewall; WebView WebSockets and browser/system services need runtime tests.
 */
public object DashboardOriginPolicy {
    public fun origin(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https" || uri.rawUserInfo != null) return null
        val host = uri.host ?: return null
        val parts = host.split('.')
        if (parts.size != 4) return null
        val ip = parts.map { part ->
            val number = part.toIntOrNull() ?: return null
            if (number !in 0..255 || part != number.toString()) return null
            number
        }
        val privateAddress = ip[0] == 10 ||
            (ip[0] == 172 && ip[1] in 16..31) ||
            (ip[0] == 192 && ip[1] == 168)
        if (!privateAddress) return null
        val port = if (uri.port == -1) (if (scheme == "https") 443 else 80) else uri.port
        if (port !in 1..65535) return null
        return "$scheme://$host:$port"
    }

    public fun allows(configured: String, target: String): Boolean {
        val expected = origin(configured) ?: return false
        return expected == origin(target)
    }
}
