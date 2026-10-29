package com.example.cookbook.data.remote

import com.example.cookbook.domain.model.AiError
import com.example.cookbook.domain.model.Ingredient
import com.example.cookbook.domain.model.MealPlanSuggestion
import com.example.cookbook.domain.model.MealSlot
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.Step
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Turns Messages API responses into domain objects, rejecting anything unusable. */
object AiResponseParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parseRecipes(response: MessagesResponse, max: Int = 3): List<Recipe> {
        val dto = decode(response, AiRecipesDto.serializer())
        val recipes = dto.recipes.mapNotNull { it.toDomainOrNull() }.take(max)
        if (recipes.isEmpty()) throw AiError.MalformedResponse("no usable recipes")
        return recipes
    }

    fun parseMealPlan(
        response: MessagesResponse,
        validRecipeIds: Set<Long>,
        defaultServings: Int,
    ): List<MealPlanSuggestion> {
        val dto = decode(response, AiMealPlanDto.serializer())
        val seen = HashSet<Pair<Int, MealSlot>>()
        val entries = dto.entries.mapNotNull { e ->
            val slot = MealSlot.entries.firstOrNull { it.name.equals(e.slot.trim(), ignoreCase = true) }
            when {
                slot == null || e.dayIndex !in 0..6 || e.recipeId !in validRecipeIds -> null
                !seen.add(e.dayIndex to slot) -> null
                else -> MealPlanSuggestion(
                    dayIndex = e.dayIndex,
                    slot = slot,
                    recipeId = e.recipeId,
                    servings = e.servings.takeIf { it in 1..100 } ?: defaultServings,
                )
            }
        }.sortedWith(compareBy({ it.dayIndex }, { it.slot.ordinal }))
        if (entries.isEmpty()) throw AiError.MalformedResponse("no usable plan entries")
        return entries
    }

    private fun <T> decode(response: MessagesResponse, strategy: DeserializationStrategy<T>): T {
        when (response.stopReason) {
            "refusal" -> throw AiError.Refused
            "max_tokens" -> throw AiError.MalformedResponse("response was cut off")
        }
        val text = response.content.filter { it.type == "text" }.joinToString("") { it.text.orEmpty() }
        if (text.isBlank()) throw AiError.MalformedResponse("empty response")
        val payload = extractJsonObject(text) ?: throw AiError.MalformedResponse("no JSON found")
        return try {
            json.decodeFromString(strategy, payload)
        } catch (e: SerializationException) {
            throw AiError.MalformedResponse("invalid JSON")
        } catch (e: IllegalArgumentException) {
            throw AiError.MalformedResponse("invalid JSON")
        }
    }

    /** Strips markdown fences / surrounding prose and returns the outermost JSON object. */
    internal fun extractJsonObject(text: String): String? {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return text.substring(start, end + 1)
    }

    private fun AiRecipeDto.toDomainOrNull(): Recipe? {
        val ingredients = ingredients.filter { it.name.isNotBlank() }.map {
            Ingredient(it.name.trim(), it.amount?.takeIf { a -> a > 0 && a.isFinite() }, it.unit.trim())
        }
        val steps = steps.filter { it.text.isNotBlank() }.map {
            Step(it.text.trim(), it.timerSeconds?.takeIf { s -> s in 1..(24 * 3600) })
        }
        if (title.isBlank() || ingredients.isEmpty() || steps.isEmpty()) return null
        return Recipe(
            title = title.trim(),
            description = description.trim(),
            servings = servings.coerceIn(1, 100),
            prepMinutes = prepMinutes.coerceIn(0, 24 * 60),
            cookMinutes = cookMinutes.coerceIn(0, 24 * 60),
            tags = (tags.map { it.trim() }.filter { it.isNotEmpty() } + "AI").distinct(),
            ingredients = ingredients,
            steps = steps,
        )
    }
}
