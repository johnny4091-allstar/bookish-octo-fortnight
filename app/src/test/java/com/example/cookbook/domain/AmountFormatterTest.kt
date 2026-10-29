package com.example.cookbook.domain

import com.example.cookbook.domain.util.AmountFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmountFormatterTest {
    @Test
    fun formatsWholeNumbers() {
        assertEquals("2", AmountFormatter.format(2.0))
        assertEquals("300", AmountFormatter.format(300.0))
        assertEquals("3", AmountFormatter.format(2.99))
    }

    @Test
    fun formatsKitchenFractions() {
        assertEquals("1/2", AmountFormatter.format(0.5))
        assertEquals("1 1/2", AmountFormatter.format(1.5))
        assertEquals("1/3", AmountFormatter.format(1.0 / 3))
        assertEquals("2 2/3", AmountFormatter.format(2 + 2.0 / 3))
        assertEquals("3/4", AmountFormatter.format(0.75))
    }

    @Test
    fun formatsOtherDecimals() {
        assertEquals("0.1", AmountFormatter.format(0.1))
        assertEquals("12.4", AmountFormatter.format(12.4))
        assertEquals("", AmountFormatter.format(null))
    }

    @Test
    fun formatsIngredientLine() {
        assertEquals("1 1/2 cup flour", AmountFormatter.formatIngredient(1.5, "cup", "flour"))
        assertEquals("2 egg", AmountFormatter.formatIngredient(2.0, "", "egg"))
        assertEquals("salt", AmountFormatter.formatIngredient(null, "", "salt"))
    }

    @Test
    fun parsesInput() {
        assertEquals(1.5, AmountFormatter.parse("1 1/2")!!, 1e-9)
        assertEquals(0.75, AmountFormatter.parse("3/4")!!, 1e-9)
        assertEquals(2.5, AmountFormatter.parse("2,5")!!, 1e-9)
        assertNull(AmountFormatter.parse("  "))
    }

    @Test(expected = NumberFormatException::class)
    fun rejectsGarbage() {
        AmountFormatter.parse("a lot")
    }

    @Test(expected = NumberFormatException::class)
    fun rejectsDivisionByZero() {
        AmountFormatter.parse("1/0")
    }

    @Test
    fun roundTripsFormattedFractions() {
        listOf(0.25, 0.5, 1.75, 3.0, 2.0 / 3).forEach {
            assertEquals(it, AmountFormatter.parse(AmountFormatter.format(it))!!, 0.01)
        }
    }
}
