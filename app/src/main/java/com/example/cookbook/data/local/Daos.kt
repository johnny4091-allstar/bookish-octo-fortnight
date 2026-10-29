package com.example.cookbook.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RecipeDao {
    @Transaction
    @Query(
        """
        SELECT * FROM recipes
        WHERE :query = ''
            OR title LIKE '%' || :query || '%'
            OR tags LIKE '%' || :query || '%'
            OR id IN (SELECT recipeId FROM ingredients WHERE name LIKE '%' || :query || '%')
        ORDER BY title COLLATE NOCASE
        """,
    )
    fun observeSearch(query: String): Flow<List<RecipeWithDetails>>

    @Transaction
    @Query("SELECT * FROM recipes WHERE id = :id")
    fun observeById(id: Long): Flow<RecipeWithDetails?>

    @Transaction
    @Query("SELECT * FROM recipes WHERE id = :id")
    suspend fun getById(id: Long): RecipeWithDetails?

    @Transaction
    @Query("SELECT * FROM recipes ORDER BY title COLLATE NOCASE")
    suspend fun getAll(): List<RecipeWithDetails>

    @Query("SELECT COUNT(*) FROM recipes")
    suspend fun count(): Int

    @Upsert
    suspend fun upsertRecipe(recipe: RecipeEntity): Long

    @Insert
    suspend fun insertIngredients(items: List<IngredientEntity>)

    @Insert
    suspend fun insertSteps(items: List<StepEntity>)

    @Query("DELETE FROM ingredients WHERE recipeId = :recipeId")
    suspend fun deleteIngredients(recipeId: Long)

    @Query("DELETE FROM steps WHERE recipeId = :recipeId")
    suspend fun deleteSteps(recipeId: Long)

    @Query("DELETE FROM recipes WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE recipes SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    /** Writes a recipe and replaces its ingredients and steps atomically. */
    @Transaction
    suspend fun saveFull(
        recipe: RecipeEntity,
        ingredients: List<IngredientEntity>,
        steps: List<StepEntity>,
    ): Long {
        val upserted = upsertRecipe(recipe)
        // @Upsert returns -1 when it updated an existing row.
        val id = if (recipe.id != 0L) recipe.id else upserted
        deleteIngredients(id)
        deleteSteps(id)
        insertIngredients(ingredients.map { it.copy(id = 0, recipeId = id) })
        insertSteps(steps.map { it.copy(id = 0, recipeId = id) })
        return id
    }
}

@Dao
interface ShoppingDao {
    @Query("SELECT * FROM shopping_items ORDER BY checked, name COLLATE NOCASE")
    fun observeAll(): Flow<List<ShoppingItemEntity>>

    @Query("SELECT * FROM shopping_items WHERE checked = 0")
    suspend fun getUnchecked(): List<ShoppingItemEntity>

    @Insert
    suspend fun insertAll(items: List<ShoppingItemEntity>)

    @Query("UPDATE shopping_items SET checked = :checked WHERE id = :id")
    suspend fun setChecked(id: Long, checked: Boolean)

    @Query("DELETE FROM shopping_items WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM shopping_items WHERE checked = 0")
    suspend fun deleteUnchecked()

    @Query("DELETE FROM shopping_items WHERE checked = 1")
    suspend fun deleteChecked()

    @Query("DELETE FROM shopping_items")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceUnchecked(items: List<ShoppingItemEntity>) {
        deleteUnchecked()
        insertAll(items)
    }
}

@Dao
interface MealPlanDao {
    @Query(
        """
        SELECT m.*, r.title AS title, r.servings AS recipeServings, r.photoUri AS photoUri
        FROM meal_plan m INNER JOIN recipes r ON r.id = m.recipeId
        WHERE m.epochDay BETWEEN :startDay AND :endDay
        ORDER BY m.epochDay, m.id
        """,
    )
    fun observeRange(startDay: Long, endDay: Long): Flow<List<MealPlanWithRecipe>>

    @Query("SELECT * FROM meal_plan WHERE epochDay BETWEEN :startDay AND :endDay ORDER BY epochDay, id")
    suspend fun getRange(startDay: Long, endDay: Long): List<MealPlanEntity>

    @Insert
    suspend fun insert(entry: MealPlanEntity): Long

    @Insert
    suspend fun insertAll(entries: List<MealPlanEntity>)

    @Query("UPDATE meal_plan SET epochDay = :epochDay, slot = :slot WHERE id = :id")
    suspend fun move(id: Long, epochDay: Long, slot: String)

    @Query("UPDATE meal_plan SET servings = :servings WHERE id = :id")
    suspend fun updateServings(id: Long, servings: Int)

    @Query("DELETE FROM meal_plan WHERE id = :id")
    suspend fun delete(id: Long)
}
