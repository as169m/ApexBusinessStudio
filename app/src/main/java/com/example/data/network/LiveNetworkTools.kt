package com.example.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.URI
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit

data class MonitorCheckOutcome(
    val isUp: Boolean,
    val httpCode: Int?,
    val responseTimeMs: Long,
    val sslDaysRemaining: Int?,
    val sslIssuer: String?,
    val errorMessage: String?
)

data class RestClientResponse(
    val statusCode: Int,
    val statusMessage: String,
    val durationMs: Long,
    val headers: Map<String, String>,
    val body: String,
    val error: String? = null
)

object LiveNetworkTools {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()
    }

    /**
     * Validates URL against SSRF rules: only http/https schemes and public routable hosts.
     */
    fun validatePublicHttpUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        val uri = try {
            URI(trimmed)
        } catch (e: Exception) {
            return "Invalid URL syntax."
        }
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") {
            return "Only HTTP and HTTPS URLs are permitted."
        }
        val host = uri.host?.lowercase() ?: return "URL must include a valid hostname."
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
            return "Blocked by SSRF guard: private or local hostnames are disallowed."
        }
        return try {
            val addresses = InetAddress.getAllByName(host)
            for (addr in addresses) {
                val ip = addr.hostAddress.orEmpty()
                if (addr.isLoopbackAddress ||
                    addr.isLinkLocalAddress ||
                    addr.isSiteLocalAddress ||
                    addr.isAnyLocalAddress ||
                    addr.isMulticastAddress ||
                    ip.startsWith("169.254.") ||
                    ip.startsWith("100.64.")
                ) {
                    return "Blocked by SSRF guard: destination resolves to private/metadata IP ($ip)."
                }
            }
            null
        } catch (e: Exception) {
            "DNS resolution failed for $host: ${e.localizedMessage ?: "unknown host"}"
        }
    }

    suspend fun runLiveMonitorCheck(
        url: String,
        expectedStatusCode: Int
    ): MonitorCheckOutcome = withContext(Dispatchers.IO) {
        val validationError = validatePublicHttpUrl(url)
        if (validationError != null) {
            return@withContext MonitorCheckOutcome(
                isUp = false,
                httpCode = null,
                responseTimeMs = 0L,
                sslDaysRemaining = null,
                sslIssuer = null,
                errorMessage = validationError
            )
        }

        val start = System.currentTimeMillis()
        try {
            val request = Request.Builder()
                .url(url.trim())
                .header("User-Agent", "ApexWebsiteMonitor/1.0")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val elapsed = System.currentTimeMillis() - start
                val cert = response.handshake?.peerCertificates?.firstOrNull() as? X509Certificate
                val sslDays = cert?.let {
                    val diffMs = it.notAfter.time - System.currentTimeMillis()
                    (diffMs / (1000L * 60 * 60 * 24)).toInt()
                }
                val issuer = cert?.issuerX500Principal?.name
                    ?.split(",")
                    ?.firstOrNull { it.trim().startsWith("O=") || it.trim().startsWith("CN=") }
                    ?.substringAfter("=")
                    ?.trim()

                val code = response.code
                val ok = code == expectedStatusCode || (expectedStatusCode == 200 && code in 200..399)
                MonitorCheckOutcome(
                    isUp = ok,
                    httpCode = code,
                    responseTimeMs = elapsed,
                    sslDaysRemaining = sslDays,
                    sslIssuer = issuer,
                    errorMessage = if (ok) null else "Expected HTTP $expectedStatusCode but received $code"
                )
            }
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - start
            MonitorCheckOutcome(
                isUp = false,
                httpCode = null,
                responseTimeMs = elapsed,
                sslDaysRemaining = null,
                sslIssuer = null,
                errorMessage = e.localizedMessage ?: "Connection failed"
            )
        }
    }

    suspend fun executeRestRequest(
        method: String,
        url: String,
        headersText: String,
        bodyText: String
    ): RestClientResponse = withContext(Dispatchers.IO) {
        val validationError = validatePublicHttpUrl(url)
        if (validationError != null) {
            return@withContext RestClientResponse(
                statusCode = 0,
                statusMessage = "Blocked",
                durationMs = 0L,
                headers = emptyMap(),
                body = "",
                error = validationError
            )
        }

        val start = System.currentTimeMillis()
        try {
            val builder = Request.Builder().url(url.trim())
            headersText.lines().forEach { line ->
                val idx = line.indexOf(':')
                if (idx > 0) {
                    val key = line.substring(0, idx).trim()
                    val value = line.substring(idx + 1).trim()
                    if (key.isNotEmpty()) builder.addHeader(key, value)
                }
            }

            val upperMethod = method.uppercase()
            val reqBody = if (upperMethod in listOf("POST", "PUT", "PATCH")) {
                bodyText.toRequestBody("application/json; charset=utf-8".toMediaType())
            } else {
                null
            }
            builder.method(upperMethod, reqBody)

            client.newCall(builder.build()).execute().use { resp ->
                val elapsed = System.currentTimeMillis() - start
                val rawBody = resp.body?.string().orEmpty().take(32_000)
                val prettyBody = formatJsonIfValid(rawBody)
                val hdrMap = resp.headers.names().associateWith { resp.headers[it].orEmpty() }
                RestClientResponse(
                    statusCode = resp.code,
                    statusMessage = resp.message,
                    durationMs = elapsed,
                    headers = hdrMap,
                    body = prettyBody
                )
            }
        } catch (e: Exception) {
            RestClientResponse(
                statusCode = 0,
                statusMessage = "Error",
                durationMs = System.currentTimeMillis() - start,
                headers = emptyMap(),
                body = "",
                error = e.localizedMessage ?: "Network request failed"
            )
        }
    }

    fun formatJsonIfValid(input: String): String {
        val trimmed = input.trim()
        return try {
            when {
                trimmed.startsWith("{") -> JSONObject(trimmed).toString(2)
                trimmed.startsWith("[") -> JSONArray(trimmed).toString(2)
                else -> input
            }
        } catch (_: Exception) {
            input
        }
    }
}
