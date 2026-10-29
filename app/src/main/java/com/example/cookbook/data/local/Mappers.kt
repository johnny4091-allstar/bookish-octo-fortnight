package com.example.cookbook.data.local

import com.example.cookbook.domain.model.Ingredient
import com.example.cookbook.domain.model.MealPlanEntry
import com.example.cookbook.domain.model.MealSlot
import com.example.cookbook.domain.model.PlannedMeal
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.ShoppingItem
import com.example.cookbook.domain.model.Step
import java.time.LocalDate

fun RecipeWithDetails.toDomain(): Recipe = Recipe(
    id = recipe.id,
    title = recipe.title,
    description = recipe.description,
    photoUri = recipe.photoUri,
    servings = recipe.servings,
    prepMinutes = recipe.prepMinutes,
    cookMinutes = recipe.cookMinutes,
    tags = recipe.tags,
    isFavorite = recipe.isFavorite,
    ingredients = ingredients.sortedBy { it.position }.map { Ingredient(it.name, it.amount, it.unit) },
    steps = steps.sortedBy { it.position }.map { Step(it.text, it.timerSeconds) },
)

fun Recipe.toEntity(): RecipeEntity = RecipeEntity(
    id = id,
    title = title.trim(),
    description = description.trim(),
    photoUri = photoUri,
    servings = servings,
    prepMinutes = prepMinutes,
    cookMinutes = cookMinutes,
    tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
    isFavorite = isFavorite,
)

fun Recipe.ingredientEntities(): List<IngredientEntity> =
    ingredients.filter { it.name.isNotBlank() }.mapIndexed { i, ing ->
        IngredientEntity(recipeId = id, position = i, name = ing.name.trim(), amount = ing.amount, unit = ing.unit.trim())
    }

fun Recipe.stepEntities(): List<StepEntity> =
    steps.filter { it.text.isNotBlank() }.mapIndexed { i, step ->
        StepEntity(recipeId = id, position = i, text = step.text.trim(), timerSeconds = step.timerSeconds?.takeIf { it > 0 })
    }

fun ShoppingItemEntity.toDomain() = ShoppingItem(id, name, amount, unit, checked)

fun ShoppingItem.toEntity() = ShoppingItemEntity(id, name, amount, unit, checked)

fun MealPlanEntity.toDomain() = MealPlanEntry(
    id = id,
    date = LocalDate.ofEpochDay(epochDay),
    slot = runCatching { MealSlot.valueOf(slot) }.getOrDefault(MealSlot.DINNER),
    recipeId = recipeId,
    servings = servings,
)

fun MealPlanEntry.toEntity() = MealPlanEntity(id, date.toEpochDay(), slot.name, recipeId, servings)

fun MealPlanWithRecipe.toDomain() = PlannedMeal(entry.toDomain(), title, recipeServings, photoUri)
