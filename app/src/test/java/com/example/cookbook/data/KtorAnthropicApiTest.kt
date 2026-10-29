package com.example.cookbook.data

import com.example.cookbook.data.remote.AiSchemas
import com.example.cookbook.data.remote.KtorAnthropicApi
import com.example.cookbook.data.remote.MessageParam
import com.example.cookbook.data.remote.MessagesRequest
import com.example.cookbook.data.remote.OutputConfig
import com.example.cookbook.data.remote.OutputFormat
import com.example.cookbook.domain.model.AiError
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class KtorAnthropicApiTest {

    private val request = MessagesRequest(
        model = "claude-opus-5-5",
        maxTokens = 16000,
        system = "sys",
        messages = listOf(MessageParam("user", "hi")),
        outputConfig = OutputConfig(OutputFormat(schema = AiSchemas.recipes)),
        fallbacks = "default",
    )

    private fun api(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): KtorAnthropicApi {
        val client = HttpClient(MockEngine(handler)) {
            expectSuccess = false
            install(ContentNegotiation) { json(KtorAnthropicApi.json) }
            install(HttpTimeout) { requestTimeoutMillis = 200 }
        }
        return KtorAnthropicApi(client)
    }

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    private suspend fun expectError(status: HttpStatusCode, body: String, headers: Map<String, String> = emptyMap()): AiError {
        val all = headersOf(*(headers + (HttpHeaders.ContentType to "application/json")).map { it.key to listOf(it.value) }.toTypedArray())
        return try {
            api { respond(body, status, all) }.createMessage("key", request)
            throw AssertionError("expected failure")
        } catch (e: AiError) {
            e
        }
    }

    @Test
    fun sendsRequiredHeadersAndBody() = runTest {
        var captured: HttpRequestData? = null
        val response = api {
            captured = it
            respond("""{"id":"msg_1","content":[{"type":"text","text":"{}"}],"stop_reason":"end_turn"}""", HttpStatusCode.OK, jsonHeaders)
        }.createMessage("sk-ant-secret", request)

        assertEquals("end_turn", response.stopReason)
        val req = captured!!
        assertEquals("https://api.anthropic.com/v1/messages", req.url.toString())
        assertEquals("sk-ant-secret", req.headers["x-api-key"])
        assertEquals("2026-10-21", req.headers["anthropic-version"])
        assertEquals("server-side-fallback-2026-07-01", req.headers["anthropic-beta"])
        val body = Json.parseToJsonElement((req.body as TextContent).text).jsonObject
        assertEquals("claude-opus-5-5", body["model"]!!.jsonPrimitive.content)
        assertEquals("16000", body["max_tokens"]!!.jsonPrimitive.content)
        assertEquals("json_schema", body["output_config"]!!.jsonObject["format"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertFalse("sampling params are rejected by this API version", body.containsKey("temperature"))
    }

    @Test
    fun omitsBetaHeaderWithoutFallbacks() = runTest {
        var captured: HttpRequestData? = null
        api {
            captured = it
            respond("""{"content":[]}""", HttpStatusCode.OK, jsonHeaders)
        }.createMessage("k", request.copy(fallbacks = null))
        assertEquals(null, captured!!.headers["anthropic-beta"])
        assertFalse((captured!!.body as TextContent).text.contains("fallbacks"))
    }

    @Test
    fun mapsHttpErrors() = runTest {
        assertEquals(AiError.InvalidApiKey, expectError(HttpStatusCode.Unauthorized, """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}"""))
        assertEquals(AiError.RateLimited(30), expectError(HttpStatusCode.TooManyRequests, """{"error":{"type":"rate_limit_error","message":"slow down"}}""", mapOf("retry-after" to "30")))
        assertEquals(AiError.RateLimited(null), expectError(HttpStatusCode.TooManyRequests, "not json"))
        assertEquals(AiError.Overloaded, expectError(HttpStatusCode(529, "Overloaded"), """{"error":{"type":"overloaded_error","message":"Overloaded"}}"""))
        assertEquals(AiError.ModelNotFound("claude-opus-5-5"), expectError(HttpStatusCode.NotFound, """{"error":{"type":"not_found_error","message":"model: x"}}"""))
        assertEquals(AiError.BadRequest("max_tokens too large"), expectError(HttpStatusCode.BadRequest, """{"error":{"type":"invalid_request_error","message":"max_tokens too large"}}"""))
        assertEquals(AiError.Server(500), expectError(HttpStatusCode.InternalServerError, "oops"))
    }

    @Test
    fun malformedSuccessBodyIsReported() = runTest {
        val error = try {
            api { respond("<html>proxy</html>", HttpStatusCode.OK, jsonHeaders) }.createMessage("k", request)
            null
        } catch (e: AiError) {
            e
        }
        assertTrue(error is AiError.MalformedResponse)
    }

    @Test
    fun networkFailureIsNoNetwork() = runTest {
        val error = try {
            api { throw IOException("Unable to resolve host") }.createMessage("k", request)
            null
        } catch (e: AiError) {
            e
        }
        assertEquals(AiError.NoNetwork, error)
    }

    @Test
    fun slowResponseIsTimeout() = runBlocking {
        val error = try {
            api {
                delay(5_000)
                respond("{}", HttpStatusCode.OK, jsonHeaders)
            }.createMessage("k", request)
            null
        } catch (e: AiError) {
            e
        }
        assertEquals(AiError.Timeout, error)
    }
}
