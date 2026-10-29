package com.example.cookbook.domain.usecase

import com.example.cookbook.domain.model.Recipe

object RecipeValidator {
    const val MAX_SERVINGS = 100
    const val MAX_MINUTES = 24 * 60

    data class Errors(
        val title: String? = null,
        val servings: String? = null,
        val prep: String? = null,
        val cook: String? = null,
        val ingredients: String? = null,
        val steps: String? = null,
    ) {
        val isValid: Boolean
            get() = listOf(title, servings, prep, cook, ingredients, steps).all { it == null }
    }

    fun validate(recipe: Recipe): Errors = Errors(
        title = if (recipe.title.isBlank()) "Title is required" else null,
        servings = if (recipe.servings !in 1..MAX_SERVINGS) "Servings must be 1–$MAX_SERVINGS" else null,
        prep = if (recipe.prepMinutes !in 0..MAX_MINUTES) "Enter 0–$MAX_MINUTES minutes" else null,
        cook = if (recipe.cookMinutes !in 0..MAX_MINUTES) "Enter 0–$MAX_MINUTES minutes" else null,
        ingredients = if (recipe.ingredients.none { it.name.isNotBlank() }) "Add at least one ingredient" else null,
        steps = if (recipe.steps.none { it.text.isNotBlank() }) "Add at least one step" else null,
    )
}
