package domain.core.source.model

import java.net.URI
import java.net.InetAddress
import java.net.Inet4Address

/**
 * Initial TV-local policy: only canonical private IPv4 addresses are accepted.
 * Runtime connections use pinned private IPv4 only; optional local names are resolved at setup.
 * No userinfo, public hosts, alternate origins or non-HTTP schemes.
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

    /** Syntax-only validation for the setup screen; no DNS lookup on the UI thread. */
    public fun serverCandidate(host: String, port: String, https: Boolean): String? {
        val name = host.trim().lowercase()
        val number = port.trim().toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        val scheme = if (https) "https" else "http"
        val candidate = "$scheme://$name:$number"
        if (origin(candidate) != null) return candidate
        // Explicitly local DNS names only. Numeric addresses must pass origin() above.
        if (name.length > 253 || name.all { it.isDigit() || it == '.' }) return null
        val labels = name.split('.')
        if (labels.any { !it.matches(Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")) }) return null
        if (labels.size != 1 && !listOf(".local", ".lan", ".home.arpa", ".fritz.box").any { name.endsWith(it) }) return null
        return candidate
    }

    /** Run on an I/O thread. Resolve once and pin the numeric LAN address to avoid DNS rebinding. */
    public fun resolveServer(candidate: String): String? {
        val uri = runCatching { URI(candidate) }.getOrNull() ?: return null
        val host = uri.host ?: return null
        val scheme = uri.scheme ?: return null
        if (uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null ||
            !uri.rawPath.isNullOrEmpty() && uri.rawPath != "/") return null
        if (scheme != "http" && scheme != "https") return null
        val port = if (uri.port == -1) (if (scheme == "https") 443 else 80) else uri.port
        val validated = serverCandidate(host, port.toString(), scheme == "https") ?: return null
        origin(validated)?.let { return it }
        // A hostname is only a setup convenience. HTTPS certificates must still match the
        // pinned IP; we never bypass certificate checks to accept a hostname certificate.
        return runCatching {
            InetAddress.getAllByName(host).filterIsInstance<Inet4Address>()
                .mapNotNull { address -> origin("$scheme://${address.hostAddress}:$port") }
                .firstOrNull()
        }.getOrNull()
    }

    public fun allows(configured: String, target: String): Boolean {
        val expected = origin(configured) ?: return false
        return expected == origin(target)
    }
}
