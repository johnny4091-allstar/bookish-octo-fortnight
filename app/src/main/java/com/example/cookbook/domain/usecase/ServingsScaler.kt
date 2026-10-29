package com.example.cookbook.domain.usecase

import com.example.cookbook.domain.model.Ingredient

/** Scales ingredient amounts proportionally from a recipe's base servings to a target. */
object ServingsScaler {
    fun factor(baseServings: Int, targetServings: Int): Double {
        require(baseServings > 0) { "Base servings must be positive" }
        require(targetServings > 0) { "Target servings must be positive" }
        return targetServings.toDouble() / baseServings
    }

    fun scale(ingredients: List<Ingredient>, baseServings: Int, targetServings: Int): List<Ingredient> {
        val f = factor(baseServings, targetServings)
        if (f == 1.0) return ingredients
        return ingredients.map { it.copy(amount = it.amount?.times(f)) }
    }
}
