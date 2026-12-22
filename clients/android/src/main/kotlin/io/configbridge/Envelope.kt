package io.configbridge

import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** AES-256-GCM envelopes and derived values, as in docs/protocol.md. */
object Envelope {
    fun randomBytes(size: Int): ByteArray = ByteArray(size).also { SecureRandom().nextBytes(it) }

    fun newAppToken(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(32))

    private fun cipher(mode: Int, key: ByteArray, iv: ByteArray, sessionId: String, direction: String): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            updateAAD("configbridge:1:$sessionId:$direction".toByteArray(Charsets.UTF_8))
        }

    fun seal(key: ByteArray, sessionId: String, direction: String, plaintext: String, iv: ByteArray = randomBytes(12)): String {
        val data = cipher(Cipher.ENCRYPT_MODE, key, iv, sessionId, direction).doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return JSONObject()
            .put("v", 1)
            .put("iv", Base64.getEncoder().encodeToString(iv))
            .put("data", Base64.getEncoder().encodeToString(data))
            .toString()
    }

    fun open(key: ByteArray, sessionId: String, direction: String, envelope: String): String {
        val json = JSONObject(envelope)
        require(json.getInt("v") == 1) { "Unsupported envelope version" }
        val iv = Base64.getDecoder().decode(json.getString("iv"))
        val data = Base64.getDecoder().decode(json.getString("data"))
        return String(cipher(Cipher.DECRYPT_MODE, key, iv, sessionId, direction).doFinal(data), Charsets.UTF_8)
    }

    /** The 4 digits shown on both the phone and the web page. */
    fun matchingCode(sessionId: String, appToken: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("$sessionId:$appToken".toByteArray(Charsets.UTF_8))
        val number = digest.take(4).fold(0L) { total, byte -> (total shl 8) or (byte.toLong() and 0xff) }
        return (number % 10000).toString().padStart(4, '0')
    }
}
