package com.example.cookbook.domain.repository

import com.example.cookbook.domain.model.Ingredient
import com.example.cookbook.domain.model.MealPlanEntry
import com.example.cookbook.domain.model.MealPlanSuggestion
import com.example.cookbook.domain.model.MealSlot
import com.example.cookbook.domain.model.PlannedMeal
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.ShoppingItem
import com.example.cookbook.domain.model.SuggestionRequest
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface RecipeRepository {
    fun observeRecipes(query: String = ""): Flow<List<Recipe>>
    fun observeRecipe(id: Long): Flow<Recipe?>
    suspend fun getRecipe(id: Long): Recipe?
    suspend fun getAll(): List<Recipe>
    /** Inserts when [Recipe.id] is 0, otherwise updates. Returns the recipe id. */
    suspend fun save(recipe: Recipe): Long
    suspend fun delete(id: Long)
    suspend fun setFavorite(id: Long, favorite: Boolean)
    suspend fun count(): Int
}

interface ShoppingRepository {
    fun observeItems(): Flow<List<ShoppingItem>>
    /** Adds ingredients, merging them with matching unchecked items already on the list. */
    suspend fun addIngredients(ingredients: List<Ingredient>)
    suspend fun addItem(name: String, amount: Double?, unit: String)
    suspend fun setChecked(id: Long, checked: Boolean)
    suspend fun delete(id: Long)
    suspend fun clearCompleted()
    suspend fun clearAll()
}

interface MealPlanRepository {
    fun observeRange(start: LocalDate, endInclusive: LocalDate): Flow<List<PlannedMeal>>
    suspend fun getRange(start: LocalDate, endInclusive: LocalDate): List<MealPlanEntry>
    suspend fun add(entry: MealPlanEntry): Long
    suspend fun move(id: Long, date: LocalDate, slot: MealSlot)
    suspend fun updateServings(id: Long, servings: Int)
    suspend fun remove(id: Long)
    /** Copies all entries from [from] onto [to] (additive). */
    suspend fun copyDay(from: LocalDate, to: LocalDate)
    suspend fun copyWeek(fromStart: LocalDate, toStart: LocalDate)
}

data class AppSettings(
    val hasApiKey: Boolean = false,
    val apiKeyHint: String = "",
    val model: String = DEFAULT_MODEL,
    val dietaryPreferences: String = "",
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 9,
    val reminderMinute: Int = 0,
) {
    companion object {
        const val DEFAULT_MODEL = "claude-opus-5-5"
    }
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun getApiKey(): String?
    suspend fun setApiKey(key: String)
    suspend fun clearApiKey()
    suspend fun setModel(model: String)
    suspend fun setDietaryPreferences(prefs: String)
    suspend fun setReminder(enabled: Boolean, hour: Int, minute: Int)
    suspend fun isSeeded(): Boolean
    suspend fun markSeeded()
}

interface AiRepository {
    suspend fun suggestRecipes(request: SuggestionRequest): Result<List<Recipe>>
    suspend fun suggestMealPlan(
        recipes: List<Recipe>,
        preferences: String,
        servings: Int,
    ): Result<List<MealPlanSuggestion>>
}
