package com.nayal.aikeyboard.service

import com.nayal.aikeyboard.domain.PromptBuilder
import com.nayal.aikeyboard.domain.ProviderConfig
import com.nayal.aikeyboard.domain.TransformRequest
import com.nayal.aikeyboard.generated.ProviderCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/** Errors with copy that's safe to show in the UI. */
sealed class ProviderError(message: String, val short: String) : Exception(message) {
    class NotConfigured(reason: String) : ProviderError(reason, "Set up a provider first")
    data object InvalidEndpoint : ProviderError("The server URL isn't valid", "Invalid server URL")
    data object Unauthorized : ProviderError("API key was rejected", "API key rejected")
    data object RateLimited : ProviderError("Rate limited — try again in a moment", "Rate limited")
    class Server(status: Int, detail: String?) : ProviderError(detail?.let { "Server error $status: $it" } ?: "Server error $status", "Server error $status")
    data object Timeout : ProviderError("The request timed out", "Timed out")
    data object Offline : ProviderError("You're offline", "Offline")
    class Network(detail: String) : ProviderError(detail, "Can't reach the server")
    data object EmptyResponse : ProviderError("The model returned an empty response", "Empty response")
    data object Decoding : ProviderError("Unexpected response from the server", "Unexpected response")
}

/** One network path for every OpenAI-compatible provider. */
class ProviderClient {

    suspend fun complete(system: String, user: String, config: ProviderConfig): String = withContext(Dispatchers.IO) {
        config.missingRequirement?.let { throw ProviderError.NotConfigured(it) }
        val url = runCatching { URL(config.endpoint) }.getOrNull()
            ?.takeIf { it.protocol == "http" || it.protocol == "https" } ?: throw ProviderError.InvalidEndpoint

        val conn = try {
            url.openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw ProviderError.Network(e.message ?: "Can't reach the server")
        }
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = ProviderCatalog.CONNECT_TIMEOUT_SECONDS * 1000
            conn.readTimeout = ProviderCatalog.REQUEST_TIMEOUT_SECONDS * 1000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            if (config.apiKey.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer ${config.apiKey}")

            val body = JSONObject()
                .put("model", config.model)
                .put("temperature", config.temperature.toDouble())
                .put("messages", JSONArray()
                    .put(JSONObject().put("role", "system").put("content", system))
                    .put(JSONObject().put("role", "user").put("content", user)))
                .toString()
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

            ensureActive()
            val status = conn.responseCode
            if (status !in 200..299) {
                val detail = conn.errorStream?.bufferedReader()?.use { it.readText() }?.let(::extractErrorMessage)
                throw when (status) {
                    401, 403 -> ProviderError.Unauthorized
                    429 -> ProviderError.RateLimited
                    else -> ProviderError.Server(status, detail)
                }
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val content = runCatching {
                JSONObject(text).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
            }.getOrElse { throw ProviderError.Decoding }.trim()
            if (content.isEmpty()) throw ProviderError.EmptyResponse
            content
        } catch (e: ProviderError) {
            throw e
        } catch (_: SocketTimeoutException) {
            throw ProviderError.Timeout
        } catch (_: UnknownHostException) {
            throw ProviderError.Offline
        } catch (e: ConnectException) {
            throw ProviderError.Network("Can't reach the server")
        } catch (e: IOException) {
            throw ProviderError.Network(e.message ?: "Network error")
        } finally {
            conn.disconnect()
        }
    }

    /** Tiny request to verify key/endpoint/model. Returns round-trip milliseconds. */
    suspend fun testConnection(config: ProviderConfig): Long {
        val start = System.nanoTime()
        complete("Reply with the single word: OK", "ping", config)
        return (System.nanoTime() - start) / 1_000_000
    }

    private fun extractErrorMessage(body: String): String? = runCatching {
        val json = JSONObject(body)
        json.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() } ?: json.optString("message").takeIf { it.isNotBlank() }
    }.getOrNull()?.take(160)
}

/** Builds the prompt, calls the provider, and cleans the output. */
class TransformService(private val client: ProviderClient = ProviderClient()) {
    suspend fun run(request: TransformRequest, text: String, config: ProviderConfig): String {
        val raw = client.complete(PromptBuilder.systemPrompt(request.instruction), text, config)
        val cleaned = PromptBuilder.cleanOutput(raw, text)
        if (cleaned.isEmpty()) throw ProviderError.EmptyResponse
        return cleaned
    }
}
