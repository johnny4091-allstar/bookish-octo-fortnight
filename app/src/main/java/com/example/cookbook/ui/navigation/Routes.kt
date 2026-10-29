package com.example.cookbook.ui.navigation

import kotlinx.serialization.Serializable

@Serializable data object RecipesRoute
@Serializable data class RecipeDetailRoute(val id: Long)
@Serializable data class RecipeEditRoute(val id: Long = 0)
@Serializable data class CookingRoute(val id: Long, val servings: Int)
@Serializable data object PlannerRoute
@Serializable data object ShoppingRoute
@Serializable data object AiRoute
@Serializable data object SettingsRoute
