package com.example.cookbook.data.repository

import com.example.cookbook.data.remote.AiResponseParser
import com.example.cookbook.data.remote.AiSchemas
import com.example.cookbook.data.remote.AnthropicApi
import com.example.cookbook.data.remote.MessageParam
import com.example.cookbook.data.remote.MessagesRequest
import com.example.cookbook.data.remote.NetworkMonitor
import com.example.cookbook.data.remote.OutputConfig
import com.example.cookbook.data.remote.OutputFormat
import com.example.cookbook.domain.model.AiError
import com.example.cookbook.domain.model.MealPlanSuggestion
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.SuggestionRequest
import com.example.cookbook.domain.repository.AiRepository
import com.example.cookbook.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiRepositoryImpl @Inject constructor(
    private val api: AnthropicApi,
    private val settings: SettingsRepository,
    private val network: NetworkMonitor,
) : AiRepository {

    override suspend fun suggestRecipes(request: SuggestionRequest): Result<List<Recipe>> = runAi { key, model ->
        val response = api.createMessage(key, buildRequest(model, RECIPE_SYSTEM, recipePrompt(request), AiSchemas.recipes))
        AiResponseParser.parseRecipes(response)
    }

    override suspend fun suggestMealPlan(
        recipes: List<Recipe>,
        preferences: String,
        servings: Int,
    ): Result<List<MealPlanSuggestion>> {
        if (recipes.isEmpty()) {
            return Result.failure(AiError.BadRequest("save some recipes first so there is something to plan with"))
        }
        return runAi { key, model ->
            val response = api.createMessage(
                key,
                buildRequest(model, PLAN_SYSTEM, mealPlanPrompt(recipes, preferences, servings), AiSchemas.mealPlan),
            )
            AiResponseParser.parseMealPlan(response, recipes.map { it.id }.toSet(), servings)
        }
    }

    private suspend fun <T> runAi(block: suspend (key: String, model: String) -> T): Result<T> {
        val key = settings.getApiKey() ?: return Result.failure(AiError.MissingApiKey)
        if (!network.isOnline()) return Result.failure(AiError.NoNetwork)
        val model = settings.settings.first().model
        return try {
            Result.success(block(key, model))
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiError) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(AiError.Unknown(e.message ?: e::class.java.simpleName))
        }
    }

    companion object {
        /** Models that accept the server-side refusal fallback `fallbacks: "default"`. */
        private val FALLBACK_MODELS = setOf("claude-fable-5-1", "claude-opus-5-5", "claude-opus-5", "claude-sonnet-5-5")

        internal fun buildRequest(model: String, system: String, prompt: String, schema: JsonObject) = MessagesRequest(
            model = model,
            maxTokens = 16000,
            system = system,
            messages = listOf(MessageParam(role = "user", content = prompt)),
            outputConfig = OutputConfig(OutputFormat(schema = schema)),
            fallbacks = if (model in FALLBACK_MODELS) "default" else null,
        )

        private const val RECIPE_SYSTEM =
            "You are an experienced home cook helping someone decide what to make. " +
                "Suggest practical recipes a home cook can follow. Use metric or common US kitchen units consistently, " +
                "give every ingredient a quantity scaled to the requested servings, and write clear, numbered-style " +
                "steps (one action per step). Respect dietary preferences strictly."

        private const val PLAN_SYSTEM =
            "You are a meal-planning assistant. Build a balanced, varied weekly plan using ONLY the recipes provided, " +
                "referenced by their id. Avoid repeating a recipe on consecutive days where possible and match " +
                "recipes to sensible meal slots (e.g. breakfast dishes at breakfast)."

        internal fun recipePrompt(r: SuggestionRequest): String = buildString {
            appendLine("Suggest exactly 3 different recipes.")
            if (r.ingredientsOnHand.isNotEmpty()) {
                appendLine("Ingredients I have on hand: ${r.ingredientsOnHand.joinToString(", ")}.")
                appendLine("Prefer recipes that use mostly these; common pantry staples are fine.")
            }
            if (r.dietaryPreferences.isNotBlank()) appendLine("Dietary preferences: ${r.dietaryPreferences.trim()}.")
            if (r.maxTotalMinutes != null) appendLine("Total time (prep + cook) must be at most ${r.maxTotalMinutes} minutes.")
            appendLine("Servings: ${r.servings}.")
        }

        internal fun mealPlanPrompt(recipes: List<Recipe>, preferences: String, servings: Int): String = buildString {
            appendLine("Plan breakfast, lunch and dinner (snacks optional) for Monday (dayIndex 0) to Sunday (dayIndex 6).")
            appendLine("Leave a slot out if no listed recipe suits it.")
            if (preferences.isNotBlank()) appendLine("Preferences: ${preferences.trim()}.")
            appendLine("Use $servings servings per meal.")
            appendLine("Available recipes:")
            recipes.forEach { r ->
                val tags = if (r.tags.isEmpty()) "" else "; tags: ${r.tags.joinToString()}"
                appendLine("- id ${r.id}: ${r.title} (${r.totalMinutes} min$tags)")
            }
        }
    }
}
