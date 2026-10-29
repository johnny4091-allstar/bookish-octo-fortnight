package com.example.cookbook.data.repository

import androidx.room.withTransaction
import com.example.cookbook.data.local.CookbookDatabase
import com.example.cookbook.data.local.ShoppingItemEntity
import com.example.cookbook.data.local.ingredientEntities
import com.example.cookbook.data.local.stepEntities
import com.example.cookbook.data.local.toDomain
import com.example.cookbook.data.local.toEntity
import com.example.cookbook.domain.model.Ingredient
import com.example.cookbook.domain.model.MealPlanEntry
import com.example.cookbook.domain.model.MealSlot
import com.example.cookbook.domain.model.PlannedMeal
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.ShoppingItem
import com.example.cookbook.domain.repository.MealPlanRepository
import com.example.cookbook.domain.repository.RecipeRepository
import com.example.cookbook.domain.repository.ShoppingRepository
import com.example.cookbook.domain.usecase.IngredientMerger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RecipeRepositoryImpl @Inject constructor(private val db: CookbookDatabase) : RecipeRepository {
    private val dao = db.recipeDao()

    override fun observeRecipes(query: String): Flow<List<Recipe>> =
        dao.observeSearch(query.trim()).map { list -> list.map { it.toDomain() } }

    override fun observeRecipe(id: Long): Flow<Recipe?> = dao.observeById(id).map { it?.toDomain() }

    override suspend fun getRecipe(id: Long): Recipe? = dao.getById(id)?.toDomain()

    override suspend fun getAll(): List<Recipe> = dao.getAll().map { it.toDomain() }

    override suspend fun save(recipe: Recipe): Long =
        dao.saveFull(recipe.toEntity(), recipe.ingredientEntities(), recipe.stepEntities())

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun setFavorite(id: Long, favorite: Boolean) = dao.setFavorite(id, favorite)

    override suspend fun count(): Int = dao.count()
}

@Singleton
class ShoppingRepositoryImpl @Inject constructor(private val db: CookbookDatabase) : ShoppingRepository {
    private val dao = db.shoppingDao()

    override fun observeItems(): Flow<List<ShoppingItem>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun addIngredients(ingredients: List<Ingredient>) {
        if (ingredients.isEmpty()) return
        db.withTransaction {
            val existing = dao.getUnchecked().map { Ingredient(it.name, it.amount, it.unit) }
            val merged = IngredientMerger.merge(existing + ingredients)
            dao.replaceUnchecked(
                merged.map { ShoppingItemEntity(name = it.name, amount = it.amount, unit = it.unit, checked = false) },
            )
        }
    }

    override suspend fun addItem(name: String, amount: Double?, unit: String) =
        addIngredients(listOf(Ingredient(name.trim(), amount, unit.trim())))

    override suspend fun setChecked(id: Long, checked: Boolean) = dao.setChecked(id, checked)

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun clearCompleted() = dao.deleteChecked()

    override suspend fun clearAll() = dao.deleteAll()
}

@Singleton
class MealPlanRepositoryImpl @Inject constructor(private val db: CookbookDatabase) : MealPlanRepository {
    private val dao = db.mealPlanDao()

    override fun observeRange(start: LocalDate, endInclusive: LocalDate): Flow<List<PlannedMeal>> =
        dao.observeRange(start.toEpochDay(), endInclusive.toEpochDay()).map { list -> list.map { it.toDomain() } }

    override suspend fun getRange(start: LocalDate, endInclusive: LocalDate): List<MealPlanEntry> =
        dao.getRange(start.toEpochDay(), endInclusive.toEpochDay()).map { it.toDomain() }

    override suspend fun add(entry: MealPlanEntry): Long = dao.insert(entry.copy(id = 0).toEntity())

    override suspend fun move(id: Long, date: LocalDate, slot: MealSlot) = dao.move(id, date.toEpochDay(), slot.name)

    override suspend fun updateServings(id: Long, servings: Int) = dao.updateServings(id, servings.coerceAtLeast(1))

    override suspend fun remove(id: Long) = dao.delete(id)

    override suspend fun copyDay(from: LocalDate, to: LocalDate) {
        val entries = dao.getRange(from.toEpochDay(), from.toEpochDay())
        dao.insertAll(entries.map { it.copy(id = 0, epochDay = to.toEpochDay()) })
    }

    override suspend fun copyWeek(fromStart: LocalDate, toStart: LocalDate) {
        val offset = ChronoUnit.DAYS.between(fromStart, toStart)
        val entries = dao.getRange(fromStart.toEpochDay(), fromStart.plusDays(6).toEpochDay())
        dao.insertAll(entries.map { it.copy(id = 0, epochDay = it.epochDay + offset) })
    }
}
