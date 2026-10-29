package com.example.cookbook.domain.usecase

import com.example.cookbook.domain.model.Ingredient
import com.example.cookbook.domain.repository.MealPlanRepository
import com.example.cookbook.domain.repository.RecipeRepository
import com.example.cookbook.domain.repository.ShoppingRepository
import java.time.LocalDate
import javax.inject.Inject

class AddRecipeToShoppingListUseCase @Inject constructor(
    private val recipes: RecipeRepository,
    private val shopping: ShoppingRepository,
) {
    suspend operator fun invoke(recipeId: Long, servings: Int) {
        val recipe = recipes.getRecipe(recipeId) ?: return
        shopping.addIngredients(ServingsScaler.scale(recipe.ingredients, recipe.servings, servings))
    }
}

/** Gathers every planned meal in a date range, scales each to its planned servings and merges. */
class AddMealPlanToShoppingListUseCase @Inject constructor(
    private val recipes: RecipeRepository,
    private val mealPlan: MealPlanRepository,
    private val shopping: ShoppingRepository,
) {
    /** Returns the number of distinct items added (0 when nothing is planned). */
    suspend operator fun invoke(start: LocalDate, endInclusive: LocalDate): Int {
        val entries = mealPlan.getRange(start, endInclusive)
        val cache = mutableMapOf<Long, com.example.cookbook.domain.model.Recipe?>()
        val all = mutableListOf<Ingredient>()
        for (entry in entries) {
            val recipe = cache.getOrPut(entry.recipeId) { recipes.getRecipe(entry.recipeId) } ?: continue
            all += ServingsScaler.scale(recipe.ingredients, recipe.servings, entry.servings.coerceAtLeast(1))
        }
        val merged = IngredientMerger.merge(all)
        if (merged.isNotEmpty()) shopping.addIngredients(merged)
        return merged.size
    }
}
