package io.configbridge

import java.net.URI
import java.util.Base64

private val LOCAL_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2")
private val SESSION_ID = Regex("[A-Za-z0-9_-]{16,64}")

/** What a ConfigBridge QR code holds. */
class ConfigBridgeLink(
    /** The server's address, ending in "/". */
    val baseUrl: String,
    val sessionId: String,
    val key: ByteArray,
    val text: String,
) {
    /** Show this to the user and ask before sending anything. */
    val host: String get() = URI(baseUrl).rawAuthority

    companion object {
        /** Returns null if the text is not a ConfigBridge code this library can use. */
        fun parse(text: String): ConfigBridgeLink? = runCatching {
            val uri = URI(text.trim())
            val host = uri.host ?: return null
            // "https://trusted@elsewhere" would mislead the person asked to approve the host.
            if (uri.rawUserInfo != null) return null
            val secure = uri.scheme == "https" || (uri.scheme == "http" && host in LOCAL_HOSTS)
            if (!secure) return null
            val parts = uri.rawFragment.orEmpty().split('&').associate {
                it.substringBefore('=') to it.substringAfter('=', "")
            }
            if (parts["configbridge"] != "1") return null
            val sessionId = parts["s"]?.takeIf(SESSION_ID::matches) ?: return null
            val key = Base64.getUrlDecoder().decode(parts["k"] ?: return null)
            if (key.size != 32) return null
            val folder = uri.rawPath.orEmpty().substringBeforeLast('/', "") + "/"
            ConfigBridgeLink("${uri.scheme}://$host${if (uri.port == -1) "" else ":${uri.port}"}$folder", sessionId, key, text.trim())
        }.getOrNull()
    }
}
