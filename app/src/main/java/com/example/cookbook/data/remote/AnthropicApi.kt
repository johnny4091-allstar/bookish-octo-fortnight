package com.example.cookbook.data.remote

import com.example.cookbook.domain.model.AiError
import io.ktor.client.HttpClient
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton

/** Thin abstraction over the Messages API so the repository can be tested with a fake. */
interface AnthropicApi {
    /** Sends one Messages request. Throws [AiError] on any failure. */
    suspend fun createMessage(apiKey: String, request: MessagesRequest): MessagesResponse
}

@Singleton
class KtorAnthropicApi @Inject constructor(
    private val client: HttpClient,
) : AnthropicApi {

    override suspend fun createMessage(apiKey: String, request: MessagesRequest): MessagesResponse {
        val response = try {
            client.post(MESSAGES_URL) {
                header("x-api-key", apiKey)
                header("anthropic-version", API_VERSION)
                if (request.fallbacks != null) header("anthropic-beta", FALLBACK_BETA)
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            throw AiError.Timeout
        } catch (e: ConnectTimeoutException) {
            throw AiError.Timeout
        } catch (e: SocketTimeoutException) {
            throw AiError.Timeout
        } catch (e: IOException) {
            throw AiError.NoNetwork
        }

        val status = response.status.value
        val body = try {
            response.bodyAsText()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw AiError.NoNetwork
        }

        if (status in 200..299) {
            return try {
                json.decodeFromString(MessagesResponse.serializer(), body)
            } catch (e: SerializationException) {
                throw AiError.MalformedResponse("unreadable response body")
            } catch (e: IllegalArgumentException) {
                throw AiError.MalformedResponse("unreadable response body")
            }
        }
        val error = runCatching { json.decodeFromString(ErrorEnvelope.serializer(), body).error }.getOrNull()
        throw mapError(status, error, response.headers["retry-after"], request.model)
    }

    companion object {
        const val MESSAGES_URL = "https://api.anthropic.com/v1/messages"
        const val API_VERSION = "2026-10-21"
        const val FALLBACK_BETA = "server-side-fallback-2026-07-01"

        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
        }

        fun mapError(status: Int, error: ErrorBody?, retryAfter: String?, model: String): AiError {
            val type = error?.type
            return when {
                status == 401 || type == "authentication_error" -> AiError.InvalidApiKey
                status == 429 || type == "rate_limit_error" -> AiError.RateLimited(retryAfter?.trim()?.toLongOrNull())
                status == 529 || type == "overloaded_error" -> AiError.Overloaded
                status == 404 || type == "not_found_error" -> AiError.ModelNotFound(model)
                status == 403 || type == "permission_error" ->
                    AiError.BadRequest(error?.message ?: "this API key doesn't have permission for this request")
                status == 402 || type == "billing_error" ->
                    AiError.BadRequest(error?.message ?: "billing issue on your Anthropic account")
                status == 408 || status == 504 -> AiError.Timeout
                status in 400..499 -> AiError.BadRequest(error?.message ?: "HTTP $status")
                else -> AiError.Server(status)
            }
        }
    }
}
