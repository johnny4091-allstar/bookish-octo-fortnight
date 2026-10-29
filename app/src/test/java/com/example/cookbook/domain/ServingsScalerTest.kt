package com.example.cookbook.domain

import com.example.cookbook.domain.model.Ingredient
import com.example.cookbook.domain.usecase.ServingsScaler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ServingsScalerTest {
    private val ingredients = listOf(
        Ingredient("flour", 300.0, "g"),
        Ingredient("egg", 2.0, ""),
        Ingredient("salt", null, "pinch"),
    )

    @Test
    fun doublesAmounts() {
        val scaled = ServingsScaler.scale(ingredients, baseServings = 4, targetServings = 8)
        assertEquals(600.0, scaled[0].amount!!, 1e-9)
        assertEquals(4.0, scaled[1].amount!!, 1e-9)
    }

    @Test
    fun scalesDownToFractions() {
        val scaled = ServingsScaler.scale(ingredients, baseServings = 4, targetServings = 1)
        assertEquals(75.0, scaled[0].amount!!, 1e-9)
        assertEquals(0.5, scaled[1].amount!!, 1e-9)
    }

    @Test
    fun nonIntegerFactor() {
        val scaled = ServingsScaler.scale(ingredients, baseServings = 3, targetServings = 5)
        assertEquals(500.0, scaled[0].amount!!, 1e-9)
        assertEquals(10.0 / 3, scaled[1].amount!!, 1e-9)
    }

    @Test
    fun unquantifiedStaysNull() {
        val scaled = ServingsScaler.scale(ingredients, 2, 6)
        assertNull(scaled[2].amount)
        assertEquals("pinch", scaled[2].unit)
    }

    @Test
    fun sameServingsReturnsSameList() {
        assertSame(ingredients, ServingsScaler.scale(ingredients, 4, 4))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZeroBase() {
        ServingsScaler.factor(0, 2)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZeroTarget() {
        ServingsScaler.factor(2, 0)
    }
}
