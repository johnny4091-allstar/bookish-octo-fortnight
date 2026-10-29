package com.example.cookbook.domain

import com.example.cookbook.domain.model.Ingredient
import com.example.cookbook.domain.usecase.IngredientMerger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IngredientMergerTest {

    @Test
    fun mergesSameNameAndUnit() {
        val merged = IngredientMerger.merge(listOf(Ingredient("Flour", 200.0, "g"), Ingredient("flour ", 100.0, "g")))
        assertEquals(1, merged.size)
        assertEquals("Flour", merged[0].name)
        assertEquals(300.0, merged[0].amount!!, 1e-9)
    }

    @Test
    fun mergesSingularAndPlural() {
        val merged = IngredientMerger.merge(
            listOf(Ingredient("egg", 2.0, ""), Ingredient("eggs", 3.0, ""), Ingredient("tomatoes", 1.0, ""), Ingredient("tomato", 2.0, "")),
        )
        assertEquals(2, merged.size)
        assertEquals(5.0, merged[0].amount!!, 1e-9)
        assertEquals(3.0, merged[1].amount!!, 1e-9)
    }

    @Test
    fun convertsCompatibleUnits() {
        val merged = IngredientMerger.merge(listOf(Ingredient("sugar", 1.0, "kg"), Ingredient("sugar", 500.0, "g")))
        assertEquals(1, merged.size)
        assertEquals("kg", merged[0].unit)
        assertEquals(1.5, merged[0].amount!!, 1e-9)
    }

    @Test
    fun convertsVolumeAliases() {
        val merged = IngredientMerger.merge(listOf(Ingredient("olive oil", 1.0, "tbsp"), Ingredient("olive oil", 3.0, "teaspoons")))
        assertEquals(1, merged.size)
        assertEquals(2.0, merged[0].amount!!, 1e-3)
    }

    @Test
    fun keepsIncompatibleUnitsSeparate() {
        val merged = IngredientMerger.merge(listOf(Ingredient("butter", 100.0, "g"), Ingredient("butter", 2.0, "tbsp")))
        assertEquals(2, merged.size)
    }

    @Test
    fun mergesUnknownUnitsOnlyWhenEqual() {
        val merged = IngredientMerger.merge(
            listOf(Ingredient("garlic", 2.0, "clove"), Ingredient("garlic", 3.0, "cloves"), Ingredient("garlic", 1.0, "head")),
        )
        assertEquals(2, merged.size)
        assertEquals(5.0, merged[0].amount!!, 1e-9)
        assertEquals("head", merged[1].unit)
    }

    @Test
    fun unquantifiedCombinesWithQuantified() {
        val merged = IngredientMerger.merge(
            listOf(Ingredient("salt", null, ""), Ingredient("salt", 1.0, "tsp"), Ingredient("pepper", null, ""), Ingredient("pepper", null, "")),
        )
        assertEquals(2, merged.size)
        assertEquals(1.0, merged[0].amount!!, 1e-9)
        assertEquals("tsp", merged[0].unit)
        assertNull(merged[1].amount)
    }

    @Test
    fun dropsBlankNamesAndPreservesOrder() {
        val merged = IngredientMerger.merge(
            listOf(Ingredient("b", 1.0, ""), Ingredient(" ", 1.0, ""), Ingredient("a", 1.0, ""), Ingredient("b", 1.0, "")),
        )
        assertEquals(listOf("b", "a"), merged.map { it.name })
    }
}
