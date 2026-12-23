package io.configbridge

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** The integration level of this client. UPDATING.md says what each level added. */
const val CONFIGBRIDGE_INTEGRATION_LEVEL = 3

/**
 * A refusal from the server. [code] is one of the codes in docs/protocol.md, such as
 * "already_used", "too_large", "rate_limited", "cancelled", "expired" or "update_required".
 */
class ConfigBridgeException(val code: String, message: String, val retryAfter: Int? = null) : IOException(message)

/**
 * One exchange with a ConfigBridge server. Every call blocks, so call it off the main thread.
 *
 * Store [save] securely before [upload], and [restore] it if your app is closed: the user
 * may still be editing.
 */
class ConfigBridgeSession(
    val link: ConfigBridgeLink,
    private val appToken: String = Envelope.newAppToken(),
    private var sealedUpload: String? = null,
) {
    /** Show this while the user edits, so they can check the page is talking to this phone. */
    val matchingCode: String get() = Envelope.matchingCode(link.sessionId, appToken)

    /**
     * Encrypts and sends `{"configbridge":1,"app":…,"form":…,"values":…,"theme":…}` (theme is optional).
     * Safe to call again after a network failure: the same bytes are sent.
     *
     * The integration level, and the name in `app.name`, are also sent unencrypted, so the server's
     * owner can see which apps use it. Pass [reportName] = false to keep the name inside the
     * encrypted settings only.
     *
     * Throws "update_required" if the server needs a newer client than this one.
     */
    fun upload(payload: JSONObject, reportName: Boolean = true) {
        val body = sealedUpload
            ?: Envelope.seal(link.key, link.sessionId, "settings", payload.toString()).also { sealedUpload = it }
        val info = try {
            JSONObject(request("GET", "info", null, null).orEmpty())
        } catch (error: ConfigBridgeException) {
            // Send anyway: only a refused upload can tell the web page why.
            if (error.code != "rate_limited") throw error
            null
        }
        // A server without levels has no minimum.
        if (info != null && info.optInt("minimumLevel", 1) > CONFIGBRIDGE_INTEGRATION_LEVEL) {
            tellPage("update_required")
            throw ConfigBridgeException(
                "update_required",
                "This app is too old to work with this server. Update the app. If there is no update, contact its developer.",
            )
        }
        val limit = info?.getInt("maxPayloadBytes")
        if (limit != null && body.toByteArray(Charsets.UTF_8).size > limit) {
            tellPage("too_large")
            throw ConfigBridgeException("too_large", "Your settings are larger than this server allows.")
        }
        val name = payload.optJSONObject("app")?.optString("name").orEmpty().takeIf { reportName }.orEmpty()
        val app = if (name.isEmpty()) "" else "&app=" + URLEncoder.encode(name, "UTF-8")
        val query = "?level=$CONFIGBRIDGE_INTEGRATION_LEVEL$app"
        known { request("PUT", "sessions/${link.sessionId}/settings$query", body, appToken) }
    }

    /** Returns the user's edits, or null if they have not saved yet. */
    fun poll(): List<Change>? {
        val envelope = known { request("GET", "sessions/${link.sessionId}/result", null, appToken) } ?: return null
        return parseChanges(Envelope.open(link.key, link.sessionId, "result", envelope))
    }

    /**
     * Polls until the user saves, riding out rate limits and short network failures.
     * Returns null if [keepWaiting] turns false. Throws if the session ends.
     */
    fun awaitChanges(keepWaiting: () -> Boolean = { true }, pollMillis: Long = 2000): List<Change>? {
        var failures = 0
        while (keepWaiting()) {
            var wait = pollMillis
            try {
                poll()?.let { return it }
                failures = 0
            } catch (error: ConfigBridgeException) {
                if (error.code != "rate_limited") throw error
                wait = (error.retryAfter ?: 5) * 1000L
            } catch (error: IOException) {
                if (++failures >= 15) throw error
            }
            Thread.sleep(wait)
        }
        return null
    }

    /** Call only after the changes are applied or stored: the server then deletes them. */
    fun acknowledge() {
        known { request("POST", "sessions/${link.sessionId}/result/ack", "", appToken) }
    }

    /** [reason] is null, "declined", "too_large", "unsupported_version" or "update_required". */
    fun cancel(reason: String? = null) {
        val body = JSONObject().apply { if (reason != null) put("reason", reason) }
        request("POST", "sessions/${link.sessionId}/cancel", body.toString(), appToken)
    }

    /** Holds the key and token: keep it in encrypted storage and delete it when done. */
    fun save(): String = JSONObject()
        .put("link", link.text)
        .put("token", appToken)
        .put("upload", sealedUpload)
        .toString()

    /** Ends the session so the page can say why. A failure here must not hide that reason from the app. */
    private fun tellPage(reason: String) {
        try {
            cancel(reason)
        } catch (_: IOException) {
        }
    }

    /** A session the server has forgotten has expired. */
    private fun <T> known(call: () -> T): T = try {
        call()
    } catch (error: ConfigBridgeException) {
        if (error.code == "not_found") throw ConfigBridgeException("expired", "This session expired.")
        throw error
    }

    private fun request(method: String, path: String, body: String?, token: String?): String? {
        val connection = URL("${link.baseUrl}api/v1/$path").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = false
            if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                val bytes = body.toByteArray(Charsets.UTF_8)
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val status = connection.responseCode
            if (status == 204) return null
            if (status in 200..299) return connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            val text = connection.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            val error = runCatching { JSONObject(text).getJSONObject("error") }.getOrNull()
            throw ConfigBridgeException(
                error?.optString("code") ?: "http_$status",
                error?.optString("message") ?: "The server answered $status.",
                connection.getHeaderField("Retry-After")?.toIntOrNull(),
            )
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        fun restore(state: String): ConfigBridgeSession {
            val json = JSONObject(state)
            val link = requireNotNull(ConfigBridgeLink.parse(json.getString("link"))) { "Invalid saved session" }
            return ConfigBridgeSession(link, json.getString("token"), json.optString("upload").ifEmpty { null })
        }
    }
}
