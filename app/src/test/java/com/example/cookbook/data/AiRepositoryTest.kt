package com.example.cookbook.data

import com.example.cookbook.data.remote.AnthropicApi
import com.example.cookbook.data.remote.ContentBlock
import com.example.cookbook.data.remote.MessagesRequest
import com.example.cookbook.data.remote.MessagesResponse
import com.example.cookbook.data.remote.NetworkMonitor
import com.example.cookbook.data.repository.AiRepositoryImpl
import com.example.cookbook.domain.model.AiError
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.SuggestionRequest
import com.example.cookbook.domain.repository.AppSettings
import com.example.cookbook.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeApi(var handler: (MessagesRequest) -> MessagesResponse) : AnthropicApi {
    val requests = mutableListOf<Pair<String, MessagesRequest>>()
    override suspend fun createMessage(apiKey: String, request: MessagesRequest): MessagesResponse {
        requests += apiKey to request
        return handler(request)
    }
}

private class FakeSettings(var key: String? = "sk-ant-test-key-1234567890", model: String = AppSettings.DEFAULT_MODEL) :
    SettingsRepository {
    private val state = MutableStateFlow(AppSettings(hasApiKey = key != null, model = model))
    override val settings: StateFlow<AppSettings> = state
    override suspend fun getApiKey() = key
    override suspend fun setApiKey(key: String) { this.key = key }
    override suspend fun clearApiKey() { key = null }
    override suspend fun setModel(model: String) { state.value = state.value.copy(model = model) }
    override suspend fun setDietaryPreferences(prefs: String) = Unit
    override suspend fun setReminder(enabled: Boolean, hour: Int, minute: Int) = Unit
    override suspend fun isSeeded() = true
    override suspend fun markSeeded() = Unit
}

private class FakeNetwork(var online: Boolean = true) : NetworkMonitor {
    override fun isOnline() = online
}

class AiRepositoryTest {
    private val ok = MessagesResponse(content = listOf(ContentBlock("text", FakeResponses.THREE_RECIPES)), stopReason = "end_turn")
    private val request = SuggestionRequest(listOf("chicken", "lemon"), "no nuts", 30, 4)

    @Test
    fun returnsThreeSuggestionsAndSendsStructuredRequest() = runTest {
        val api = FakeApi { ok }
        val repo = AiRepositoryImpl(api, FakeSettings(), FakeNetwork())
        val result = repo.suggestRecipes(request)
        assertEquals(3, result.getOrThrow().size)

        val (key, sent) = api.requests.single()
        assertEquals("sk-ant-test-key-1234567890", key)
        assertEquals("claude-opus-5-5", sent.model)
        assertEquals("json_schema", sent.outputConfig!!.format.type)
        assertEquals("default", sent.fallbacks)
        val prompt = sent.messages.single().content
        assertTrue(prompt.contains("chicken, lemon"))
        assertTrue(prompt.contains("no nuts"))
        assertTrue(prompt.contains("at most 30 minutes"))
        assertTrue(prompt.contains("Servings: 4"))
    }

    @Test
    fun usesConfiguredModelAndOmitsFallbackForOtherModels() = runTest {
        val api = FakeApi { ok }
        AiRepositoryImpl(api, FakeSettings(model = "claude-haiku-5-5"), FakeNetwork()).suggestRecipes(request)
        assertEquals("claude-haiku-5-5", api.requests.single().second.model)
        assertNull(api.requests.single().second.fallbacks)
    }

    @Test
    fun missingKeyFailsWithoutCallingApi() = runTest {
        val api = FakeApi { ok }
        val result = AiRepositoryImpl(api, FakeSettings(key = null), FakeNetwork()).suggestRecipes(request)
        assertEquals(AiError.MissingApiKey, result.exceptionOrNull())
        assertTrue(api.requests.isEmpty())
    }

    @Test
    fun offlineFailsWithoutCallingApi() = runTest {
        val api = FakeApi { ok }
        val result = AiRepositoryImpl(api, FakeSettings(), FakeNetwork(online = false)).suggestRecipes(request)
        assertEquals(AiError.NoNetwork, result.exceptionOrNull())
        assertTrue(api.requests.isEmpty())
    }

    @Test
    fun apiErrorsPropagateAsResults() = runTest {
        val errors = listOf(AiError.RateLimited(12), AiError.Timeout, AiError.Overloaded, AiError.InvalidApiKey)
        for (error in errors) {
            val repo = AiRepositoryImpl(FakeApi { throw error }, FakeSettings(), FakeNetwork())
            assertEquals(error, repo.suggestRecipes(request).exceptionOrNull())
        }
    }

    @Test
    fun malformedModelOutputBecomesMalformedError() = runTest {
        val api = FakeApi { MessagesResponse(content = listOf(ContentBlock("text", "{\"recipes\": [oops")), stopReason = "end_turn") }
        val error = AiRepositoryImpl(api, FakeSettings(), FakeNetwork()).suggestRecipes(request).exceptionOrNull()
        assertTrue(error is AiError.MalformedResponse)
    }

    @Test
    fun unexpectedExceptionsAreWrapped() = runTest {
        val api = FakeApi { throw IllegalStateException("boom") }
        val error = AiRepositoryImpl(api, FakeSettings(), FakeNetwork()).suggestRecipes(request).exceptionOrNull()
        assertEquals(AiError.Unknown("boom"), error)
    }

    @Test
    fun mealPlanUsesSavedRecipeIds() = runTest {
        val recipes = listOf(
            Recipe(id = 7, title = "Oats", servings = 1, tags = listOf("Breakfast")),
            Recipe(id = 9, title = "Curry", servings = 4),
        )
        val api = FakeApi {
            MessagesResponse(
                content = listOf(
                    ContentBlock(
                        "text",
                        """{"entries":[{"dayIndex":0,"slot":"BREAKFAST","recipeId":7,"servings":2},
                           {"dayIndex":0,"slot":"DINNER","recipeId":9,"servings":2},
                           {"dayIndex":1,"slot":"DINNER","recipeId":123,"servings":2}]}""",
                    ),
                ),
                stopReason = "end_turn",
            )
        }
        val plan = AiRepositoryImpl(api, FakeSettings(), FakeNetwork()).suggestMealPlan(recipes, "", 2).getOrThrow()
        assertEquals(listOf(7L, 9L), plan.map { it.recipeId })
        val prompt = api.requests.single().second.messages.single().content
        assertTrue(prompt.contains("id 7: Oats"))
        assertTrue(prompt.contains("id 9: Curry"))
    }

    @Test
    fun mealPlanWithNoRecipesFailsFast() = runTest {
        val api = FakeApi { ok }
        val result = AiRepositoryImpl(api, FakeSettings(), FakeNetwork()).suggestMealPlan(emptyList(), "", 2)
        assertTrue(result.exceptionOrNull() is AiError.BadRequest)
        assertTrue(api.requests.isEmpty())
    }
}
