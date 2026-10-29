package com.example.cookbook.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.cookbook.data.local.CookbookDatabase
import com.example.cookbook.data.local.ingredientEntities
import com.example.cookbook.data.local.stepEntities
import com.example.cookbook.data.local.toDomain
import com.example.cookbook.data.local.toEntity
import com.example.cookbook.data.repository.MealPlanRepositoryImpl
import com.example.cookbook.data.repository.RecipeRepositoryImpl
import com.example.cookbook.data.repository.ShoppingRepositoryImpl
import com.example.cookbook.data.seed.SampleRecipes
import com.example.cookbook.domain.model.Ingredient
import com.example.cookbook.domain.model.MealPlanEntry
import com.example.cookbook.domain.model.MealSlot
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.Step
import com.example.cookbook.domain.usecase.AddMealPlanToShoppingListUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class DatabaseTest {
    private lateinit var db: CookbookDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, CookbookDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    private val pasta = Recipe(
        title = "Pasta",
        servings = 2,
        tags = listOf("Dinner", "Quick"),
        ingredients = listOf(Ingredient("spaghetti", 200.0, "g"), Ingredient("garlic", 2.0, "clove")),
        steps = listOf(Step("Boil", 540), Step("Toss")),
    )

    // --- DAO -------------------------------------------------------------------------------

    @Test
    fun daoSavesAndReadsRecipeWithChildrenInOrder() = runTest {
        val dao = db.recipeDao()
        val id = dao.saveFull(pasta.toEntity(), pasta.ingredientEntities(), pasta.stepEntities())
        val loaded = dao.getById(id)!!.toDomain()
        assertEquals(pasta.copy(id = id), loaded)
    }

    @Test
    fun daoUpdateReplacesChildrenWithoutChangingId() = runTest {
        val dao = db.recipeDao()
        val id = dao.saveFull(pasta.toEntity(), pasta.ingredientEntities(), pasta.stepEntities())
        val edited = pasta.copy(id = id, title = "Garlic pasta", ingredients = listOf(Ingredient("penne", 250.0, "g")))
        val savedId = dao.saveFull(edited.toEntity(), edited.ingredientEntities(), edited.stepEntities())
        assertEquals(id, savedId)
        assertEquals(1, dao.count())
        val loaded = dao.getById(id)!!.toDomain()
        assertEquals("Garlic pasta", loaded.title)
        assertEquals(listOf("penne"), loaded.ingredients.map { it.name })
    }

    @Test
    fun daoSearchMatchesTitleIngredientAndTag() = runTest {
        val repo = RecipeRepositoryImpl(db)
        SampleRecipes.all.forEach { repo.save(it) }
        assertEquals(listOf("Spaghetti Aglio e Olio"), repo.observeRecipes("aglio").first().map { it.title })
        assertEquals(
            listOf("Banana Bread"),
            repo.observeRecipes("bananas").first().map { it.title },
        )
        assertEquals(setOf("Chicken Stir-Fry", "Spaghetti Aglio e Olio"), repo.observeRecipes("garlic").first().map { it.title }.toSet())
        assertEquals(setOf("Greek Salad", "Classic Pancakes", "Banana Bread"), repo.observeRecipes("vegetarian").first().map { it.title }.toSet())
        assertEquals(5, repo.observeRecipes("").first().size)
        assertTrue(repo.observeRecipes("zzz").first().isEmpty())
    }

    @Test
    fun daoFavoriteAndDeleteCascades() = runTest {
        val recipes = RecipeRepositoryImpl(db)
        val plan = MealPlanRepositoryImpl(db)
        val id = recipes.save(pasta)
        recipes.setFavorite(id, true)
        assertTrue(recipes.getRecipe(id)!!.isFavorite)

        plan.add(MealPlanEntry(date = LocalDate.of(2026, 10, 26), slot = MealSlot.DINNER, recipeId = id, servings = 2))
        recipes.delete(id)
        assertNull(recipes.getRecipe(id))
        assertTrue(plan.getRange(LocalDate.of(2026, 10, 26), LocalDate.of(2026, 11, 1)).isEmpty())
        assertTrue(db.recipeDao().getAll().isEmpty())
    }

    // --- Shopping list ---------------------------------------------------------------------

    @Test
    fun shoppingMergesDuplicatesAndKeepsCheckedSeparate() = runTest {
        val shopping = ShoppingRepositoryImpl(db)
        shopping.addIngredients(listOf(Ingredient("Flour", 200.0, "g"), Ingredient("eggs", 2.0, "")))
        shopping.addIngredients(listOf(Ingredient("flour", 0.3, "kg"), Ingredient("egg", 1.0, "")))
        var items = shopping.observeItems().first()
        assertEquals(2, items.size)
        assertEquals(500.0, items.first { it.name == "Flour" }.amount!!, 1e-6)
        assertEquals(3.0, items.first { it.name == "eggs" }.amount!!, 1e-6)

        val eggs = items.first { it.name == "eggs" }
        shopping.setChecked(eggs.id, true)
        shopping.addIngredients(listOf(Ingredient("egg", 6.0, "")))
        items = shopping.observeItems().first()
        assertEquals(3, items.size)
        assertEquals(1, items.count { it.checked })

        shopping.clearCompleted()
        items = shopping.observeItems().first()
        assertFalse(items.any { it.checked })
        assertEquals(2, items.size)
    }

    // --- Meal plan -------------------------------------------------------------------------

    @Test
    fun mealPlanMoveCopyAndWeekShoppingList() = runTest {
        val recipes = RecipeRepositoryImpl(db)
        val plan = MealPlanRepositoryImpl(db)
        val shopping = ShoppingRepositoryImpl(db)
        val pastaId = recipes.save(pasta)
        val monday = LocalDate.of(2026, 10, 26)

        val entryId = plan.add(MealPlanEntry(date = monday, slot = MealSlot.LUNCH, recipeId = pastaId, servings = 4))
        plan.add(MealPlanEntry(date = monday.plusDays(2), slot = MealSlot.DINNER, recipeId = pastaId, servings = 2))
        plan.move(entryId, monday.plusDays(1), MealSlot.DINNER)

        val week = plan.observeRange(monday, monday.plusDays(6)).first()
        assertEquals(2, week.size)
        assertEquals(monday.plusDays(1), week[0].entry.date)
        assertEquals(MealSlot.DINNER, week[0].entry.slot)
        assertEquals("Pasta", week[0].recipeTitle)

        plan.copyDay(monday.plusDays(1), monday.plusDays(3))
        plan.copyWeek(monday, monday.plusWeeks(1))
        assertEquals(3, plan.getRange(monday, monday.plusDays(6)).size)
        assertEquals(3, plan.getRange(monday.plusWeeks(1), monday.plusWeeks(1).plusDays(6)).size)

        // 4 + 2 + 4 servings of a 2-serving recipe = 5x the ingredients.
        val added = AddMealPlanToShoppingListUseCase(recipes, plan, shopping)(monday, monday.plusDays(6))
        assertEquals(2, added)
        val items = shopping.observeItems().first()
        assertEquals(1000.0, items.first { it.name == "spaghetti" }.amount!!, 1e-6)
        assertEquals(10.0, items.first { it.name == "garlic" }.amount!!, 1e-6)
    }
}
