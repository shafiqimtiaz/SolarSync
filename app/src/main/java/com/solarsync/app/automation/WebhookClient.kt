package com.solarsync.app.automation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/** Result of one webhook call, in words a user can read. */
data class WebhookResult(val ok: Boolean, val detail: String)

/**
 * Sends a small JSON body to a user-chosen HTTPS URL. It uses HttpURLConnection on purpose: the app has no
 * network library, and one POST does not need one. Redirects are not followed, so the URL the user typed is
 * the only host that sees the data.
 */
@Singleton
class WebhookClient @Inject constructor() {

    suspend fun post(url: String, payload: String, headerName: String?, headerValue: String?): WebhookResult =
        withContext(Dispatchers.IO) {
            val trimmed = url.trim()
            if (!trimmed.startsWith("https://", ignoreCase = true)) {
                return@withContext WebhookResult(false, "Only https:// addresses are allowed")
            }
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(trimmed).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    instanceFollowRedirects = false
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("User-Agent", "SolarSync")
                    if (!headerName.isNullOrBlank() && !headerValue.isNullOrBlank()) {
                        setRequestProperty(headerName.trim(), headerValue.trim())
                    }
                }
                connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val ok = code in 200..299
                WebhookResult(ok, if (ok) "Sent (HTTP $code)" else "Server answered HTTP $code")
            } catch (e: Exception) {
                WebhookResult(false, "Could not reach the server: ${e.javaClass.simpleName}")
            } finally {
                connection?.disconnect()
            }
        }

    private companion object {
        const val TIMEOUT_MS = 8_000
    }
}
