package com.example.cookbook.data

import com.example.cookbook.data.io.ImportException
import com.example.cookbook.data.io.RecipeJsonCodec
import com.example.cookbook.data.seed.SampleRecipes
import com.example.cookbook.domain.model.Ingredient
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeJsonCodecTest {

    @Test
    fun roundTripsAllFields() {
        val original = SampleRecipes.all.mapIndexed { i, r -> r.copy(id = i + 10L) }
        val imported = RecipeJsonCodec.import(RecipeJsonCodec.export(original))
        assertEquals(original.size, imported.size)
        // Ids are reset so imports never overwrite existing recipes.
        assertEquals(original.map { it.copy(id = 0) }, imported)
    }

    @Test
    fun exportContainsFormatMarker() {
        val json = RecipeJsonCodec.export(listOf(SampleRecipes.all.first()))
        assertTrue(json.contains("\"format\": \"com.example.cookbook.recipes\""))
        assertTrue(json.contains("\"isFavorite\""))
    }

    @Test
    fun dropsLocalPhotoUrisButKeepsWebUrls() {
        val local = Recipe(title = "A", servings = 1, photoUri = "file:///data/photos/x.jpg")
        val web = Recipe(title = "B", servings = 1, photoUri = "https://example.com/b.jpg")
        val imported = RecipeJsonCodec.import(RecipeJsonCodec.export(listOf(local, web)))
        assertNull(imported[0].photoUri)
        assertEquals("https://example.com/b.jpg", imported[1].photoUri)
    }

    @Test
    fun importsBareArrayAndSingleObject() {
        val array = """[{"title":"Toast","servings":1,"ingredients":[{"name":"bread","amount":2}],"steps":[{"text":"Toast it"}]}]"""
        assertEquals("Toast", RecipeJsonCodec.import(array).single().title)
        val single = """{"title":"Tea","steps":[{"text":"Steep","timerSeconds":180}]}"""
        val tea = RecipeJsonCodec.import(single).single()
        assertEquals(Step("Steep", 180), tea.steps.single())
        assertEquals(1, tea.servings)
    }

    @Test
    fun ignoresUnknownFieldsAndSanitises() {
        val json = """{"recipes":[{"title":"  Soup ","servings":-3,"prepMinutes":99999,"extra":true,
            "ingredients":[{"name":"water","amount":0,"unit":"l"},{"name":""}],"steps":[{"text":" "},{"text":"Boil","timerSeconds":0}]}]}"""
        val soup = RecipeJsonCodec.import(json).single()
        assertEquals("Soup", soup.title)
        assertEquals(1, soup.servings)
        assertEquals(24 * 60, soup.prepMinutes)
        assertEquals(listOf(Ingredient("water", null, "l")), soup.ingredients)
        assertEquals(listOf(Step("Boil", null)), soup.steps)
    }

    @Test
    fun skipsRecipesWithoutTitle() {
        val json = """[{"title":""},{"title":"Ok"}]"""
        assertEquals(listOf("Ok"), RecipeJsonCodec.import(json).map { it.title })
    }

    @Test(expected = ImportException::class)
    fun rejectsInvalidJson() {
        RecipeJsonCodec.import("{ not json")
    }

    @Test(expected = ImportException::class)
    fun rejectsNonJson() {
        RecipeJsonCodec.import("hello")
    }

    @Test(expected = ImportException::class)
    fun rejectsEmptyFile() {
        RecipeJsonCodec.import("   ")
    }

    @Test(expected = ImportException::class)
    fun rejectsFileWithNoValidRecipes() {
        RecipeJsonCodec.import("""{"recipes":[]}""")
    }
}
