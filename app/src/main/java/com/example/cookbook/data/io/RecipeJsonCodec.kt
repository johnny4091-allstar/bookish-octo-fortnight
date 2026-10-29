package com.example.cookbook.data.io

import com.example.cookbook.domain.model.Ingredient
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.Step
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class RecipeFileDto(
    val format: String = FORMAT,
    val version: Int = 1,
    val recipes: List<RecipeDto>,
) {
    companion object {
        const val FORMAT = "com.example.cookbook.recipes"
    }
}

@Serializable
data class RecipeDto(
    val title: String,
    val description: String = "",
    val photoUri: String? = null,
    val servings: Int = 1,
    val prepMinutes: Int = 0,
    val cookMinutes: Int = 0,
    val tags: List<String> = emptyList(),
    @SerialName("isFavorite") val favorite: Boolean = false,
    val ingredients: List<IngredientDto> = emptyList(),
    val steps: List<StepDto> = emptyList(),
)

@Serializable
data class IngredientDto(val name: String, val amount: Double? = null, val unit: String = "")

@Serializable
data class StepDto(val text: String, val timerSeconds: Int? = null)

class ImportException(message: String) : Exception(message)

/** Serialises recipes to and from the app's portable JSON format. */
object RecipeJsonCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun export(recipes: List<Recipe>): String =
        json.encodeToString(RecipeFileDto.serializer(), RecipeFileDto(recipes = recipes.map { it.toDto() }))

    /**
     * Parses an export file (or a bare array of recipes, or a single recipe object).
     * Imported recipes get id 0 so they are inserted as new; local file photo URIs are dropped
     * because they don't exist on the importing device.
     */
    fun import(text: String): List<Recipe> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) throw ImportException("The file is empty.")
        val dtos = try {
            when (trimmed.first()) {
                '[' -> json.decodeFromString(ListSerializer(RecipeDto.serializer()), trimmed)
                '{' -> if ("\"recipes\"" in trimmed) {
                    json.decodeFromString(RecipeFileDto.serializer(), trimmed).recipes
                } else {
                    listOf(json.decodeFromString(RecipeDto.serializer(), trimmed))
                }
                else -> throw ImportException("This doesn't look like a recipe JSON file.")
            }
        } catch (e: SerializationException) {
            throw ImportException("Couldn't read the file: ${e.message?.lineSequence()?.firstOrNull() ?: "invalid JSON"}")
        } catch (e: IllegalArgumentException) {
            throw ImportException("Couldn't read the file: ${e.message ?: "invalid JSON"}")
        }
        val recipes = dtos.mapNotNull { it.toDomainOrNull() }
        if (recipes.isEmpty()) throw ImportException("No valid recipes found in the file.")
        return recipes
    }

    private fun Recipe.toDto() = RecipeDto(
        title = title,
        description = description,
        photoUri = photoUri?.takeIf { it.startsWith("http://") || it.startsWith("https://") },
        servings = servings,
        prepMinutes = prepMinutes,
        cookMinutes = cookMinutes,
        tags = tags,
        favorite = isFavorite,
        ingredients = ingredients.map { IngredientDto(it.name, it.amount, it.unit) },
        steps = steps.map { StepDto(it.text, it.timerSeconds) },
    )

    private fun RecipeDto.toDomainOrNull(): Recipe? {
        if (title.isBlank()) return null
        return Recipe(
            id = 0,
            title = title.trim(),
            description = description.trim(),
            photoUri = photoUri?.takeIf { it.startsWith("http://") || it.startsWith("https://") },
            servings = servings.coerceIn(1, 100),
            prepMinutes = prepMinutes.coerceIn(0, 24 * 60),
            cookMinutes = cookMinutes.coerceIn(0, 24 * 60),
            tags = tags.map { it.trim() }.filter { it.isNotEmpty() },
            isFavorite = favorite,
            ingredients = ingredients.filter { it.name.isNotBlank() }
                .map { Ingredient(it.name.trim(), it.amount?.takeIf { a -> a > 0 }, it.unit.trim()) },
            steps = steps.filter { it.text.isNotBlank() }
                .map { Step(it.text.trim(), it.timerSeconds?.takeIf { s -> s > 0 }) },
        )
    }
}
