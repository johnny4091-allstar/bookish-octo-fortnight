package com.example.cookbook.data.seed

import com.example.cookbook.domain.repository.RecipeRepository
import com.example.cookbook.domain.repository.SettingsRepository
import javax.inject.Inject

/** Inserts sample recipes once, on first launch. Deleting them later won't bring them back. */
class Seeder @Inject constructor(
    private val recipes: RecipeRepository,
    private val settings: SettingsRepository,
) {
    suspend fun seedIfNeeded() {
        if (settings.isSeeded()) return
        if (recipes.count() == 0) {
            SampleRecipes.all.forEach { recipes.save(it) }
        }
        settings.markSeeded()
    }
}
