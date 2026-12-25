package io.configbridge

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** The integration level of this client. UPDATING.md says what each level added. */
const val CONFIGBRIDGE_INTEGRATION_LEVEL = 10

/**
 * A refusal from the server. [code] is one of the codes in docs/protocol.md, such as
 * "already_used", "too_large", "rate_limited", "cancelled", "expired" or "update_required".
 */
class ConfigBridgeException(val code: String, message: String, val retryAfter: Int? = null) : IOException(message)

/**
 * A test the user asked for on the web page: the [action] id from your form, and their unsaved
 * [changes] to the settings it names. Treat both as untrusted.
 */
data class TestRequest(val number: Int, val action: String, val changes: List<Change>)

/** What the page shows. [errors] puts a message under a setting, by its path. */
data class TestResult(val ok: Boolean, val message: String, val errors: Map<String, String> = emptyMap())

/**
 * One exchange with a ConfigBridge server. Every call blocks, so call it off the main thread.
 *
 * Store [save] securely before [upload], and [restore] it if your app is closed: the user
 * may still be editing.
 *
 * A guided setup sends further forms into the same session, if [maxSteps] is more than 1: after
 * [awaitChanges], store what came back, then call [prepareNextStep], store [save], and call
 * [sendNextStep]. After the last step call [acknowledge].
 */
class ConfigBridgeSession(
    val link: ConfigBridgeLink,
    private val appToken: String = Envelope.newAppToken(),
    private var sealedUpload: String? = null,
    step: Int = 1,
    private var unsent: Boolean = false,
) {
    /** Which form of the session this is, from 1. */
    var step: Int = step
        private set

    /** Show this while the user edits, so they can check the page is talking to this phone. */
    val matchingCode: String get() = Envelope.matchingCode(link.sessionId, appToken)

    /**
     * How many forms one session may hold on this server. 1 means a server without guided setup: it
     * also ignores instructions, links, read-only, required and format checks and errors, so do not
     * build a form that relies on them.
     */
    fun maxSteps(): Int = JSONObject(request("GET", "info", null, null).orEmpty()).optInt("maxSteps", 1)

    /**
     * What this server's page can do, such as "showIf" and "file". Empty on an older server, which
     * shows every setting and cannot take files.
     */
    fun features(): Set<String> {
        val list = JSONObject(request("GET", "info", null, null).orEmpty()).optJSONArray("features") ?: return emptySet()
        return List(list.length()) { list.getString(it) }.toSet()
    }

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
        check(step == 1) { "Use prepareNextStep and sendNextStep after the first form" }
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

    /**
     * Seals the next form of a guided setup without sending it, so that [save] can be stored first.
     * Store the last changes before calling [sendNextStep]: that deletes them from the server.
     */
    fun prepareNextStep(payload: JSONObject) {
        check(!unsent) { "The last form has not been sent yet" }
        step++
        sealedUpload = Envelope.seal(link.key, link.sessionId, bound("settings"), payload.toString())
        unsent = true
    }

    /**
     * Sends the form from [prepareNextStep]. Safe to call again after a network failure, and [poll]
     * calls it for you if it has not succeeded yet.
     *
     * Throws "cancelled" if the page was closed, and "already_used" from a server without guided
     * setup: store the changes, call [acknowledge], and start a new session.
     */
    fun sendNextStep() {
        if (!unsent) return
        val query = "?level=$CONFIGBRIDGE_INTEGRATION_LEVEL&step=$step"
        try {
            known { request("PUT", "sessions/${link.sessionId}/settings$query", sealedUpload, appToken) }
        } catch (error: ConfigBridgeException) {
            // This form can never be sent, so make room for a smaller one.
            if (error.code == "too_large") {
                step--
                sealedUpload = null
                unsent = false
            }
            throw error
        }
        unsent = false
    }

    /**
     * Returns the user's edits to the current form, or null if they have not saved yet.
     *
     * With [onTest], a test asked for on the page is run by it, on this thread, and answered.
     */
    fun poll(onTest: ((TestRequest) -> TestResult)? = null): List<Change>? {
        sendNextStep()
        val query = if (onTest == null) "" else "?tests=1"
        val reply = known { request("GET", "sessions/${link.sessionId}/result$query", null, appToken) } ?: return null
        val test = JSONObject(reply).optJSONObject("test")
        if (test != null) {
            if (onTest != null) answer(test, onTest)
            return null
        }
        return parseChanges(Envelope.open(link.key, link.sessionId, bound("result"), reply))
    }

    /** The last test run, so that none is run twice, and its answer until the server has it. */
    private var tested = "0:0"
    private var unanswered: String? = null

    private fun answer(test: JSONObject, onTest: (TestRequest) -> TestResult) {
        val number = test.getInt("n")
        if (tested != "$step:$number") {
            // The number and step are part of what is encrypted, so an old request cannot be replayed.
            val asked = JSONObject(
                Envelope.open(link.key, link.sessionId, "test:$step:$number", test.getJSONObject("envelope").toString()),
            )
            tested = "$step:$number"
            val result = try {
                onTest(TestRequest(number, asked.getString("action"), changesIn(asked)))
            } catch (error: Exception) {
                TestResult(false, "The test could not be run.")
            }
            unanswered = sealedAnswer(number, result)
        }
        // Still here after a network failure: send it again without running the test again.
        val body = unanswered ?: return
        try {
            request("PUT", "sessions/${link.sessionId}/test/answer?step=$step&n=$number", body, appToken)
        } catch (error: ConfigBridgeException) {
            // The user saved, or asked again, while the test ran: the answer is no longer wanted.
            if (error.code !in setOf("not_ready", "too_large")) throw error
        }
        unanswered = null
    }

    /** Messages are cut short so that the answer always fits what the server takes. */
    private fun sealedAnswer(number: Int, result: TestResult): String {
        val errors = JSONObject()
        result.errors.entries.take(20).forEach { errors.put(it.key, it.value.take(200)) }
        val body = JSONObject().put("configbridge", 1).put("ok", result.ok)
            .put("message", result.message.take(1000)).put("errors", errors)
        return Envelope.seal(link.key, link.sessionId, "test-answer:$step:$number", body.toString())
    }

    /** From the second form, the step is part of what is encrypted, so one cannot stand in for another. */
    private fun bound(direction: String) = if (step > 1) "$direction:$step" else direction

    /**
     * Polls until the user saves, riding out rate limits and short network failures.
     * Returns null if [keepWaiting] turns false. Throws if the session ends.
     */
    fun awaitChanges(
        keepWaiting: () -> Boolean = { true },
        pollMillis: Long = 2000,
        onTest: ((TestRequest) -> TestResult)? = null,
    ): List<Change>? {
        var failures = 0
        while (keepWaiting()) {
            var wait = pollMillis
            try {
                poll(onTest)?.let { return it }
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
        .put("step", step)
        .put("unsent", unsent)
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
            val upload = json.optString("upload").ifEmpty { null }
            return ConfigBridgeSession(link, json.getString("token"), upload, json.optInt("step", 1), json.optBoolean("unsent"))
        }
    }
}
