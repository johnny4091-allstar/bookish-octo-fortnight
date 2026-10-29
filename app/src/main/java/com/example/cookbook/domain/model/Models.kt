package com.example.cookbook.domain.model

import java.time.LocalDate

data class Ingredient(
    val name: String,
    /** Null when the ingredient is unquantified ("salt, to taste"). */
    val amount: Double?,
    val unit: String,
)

data class Step(
    val text: String,
    val timerSeconds: Int? = null,
)

data class Recipe(
    val id: Long = 0,
    val title: String,
    val description: String = "",
    val photoUri: String? = null,
    val servings: Int,
    val prepMinutes: Int = 0,
    val cookMinutes: Int = 0,
    val tags: List<String> = emptyList(),
    val isFavorite: Boolean = false,
    val ingredients: List<Ingredient> = emptyList(),
    val steps: List<Step> = emptyList(),
) {
    val totalMinutes: Int get() = prepMinutes + cookMinutes
}

data class ShoppingItem(
    val id: Long = 0,
    val name: String,
    val amount: Double?,
    val unit: String,
    val checked: Boolean = false,
)

enum class MealSlot(val label: String) {
    BREAKFAST("Breakfast"),
    LUNCH("Lunch"),
    DINNER("Dinner"),
    SNACK("Snack"),
}

data class MealPlanEntry(
    val id: Long = 0,
    val date: LocalDate,
    val slot: MealSlot,
    val recipeId: Long,
    val servings: Int,
)

/** A meal plan entry joined with the bits of its recipe the planner needs to display. */
data class PlannedMeal(
    val entry: MealPlanEntry,
    val recipeTitle: String,
    val recipeServings: Int,
    val photoUri: String?,
)
