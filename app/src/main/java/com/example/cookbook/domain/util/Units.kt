package com.example.cookbook.domain.util

/** Measurement dimension a unit belongs to; amounts only combine within one dimension. */
enum class Dimension { VOLUME, MASS, COUNT, OTHER }

/**
 * Canonical unit with its size relative to the dimension's base unit
 * (millilitres for volume, grams for mass).
 */
data class UnitInfo(val canonical: String, val dimension: Dimension, val toBase: Double)

object Units {
    private val table: Map<String, UnitInfo> = buildMap {
        fun add(info: UnitInfo, vararg aliases: String) {
            put(info.canonical, info)
            aliases.forEach { put(it, info) }
        }
        add(UnitInfo("tsp", Dimension.VOLUME, 4.92892), "teaspoon", "teaspoons", "tsps")
        add(UnitInfo("tbsp", Dimension.VOLUME, 14.7868), "tablespoon", "tablespoons", "tbsps", "tbs", "tbl")
        add(UnitInfo("cup", Dimension.VOLUME, 236.588), "cups", "c")
        add(UnitInfo("fl oz", Dimension.VOLUME, 29.5735), "floz", "fluid ounce", "fluid ounces")
        add(UnitInfo("ml", Dimension.VOLUME, 1.0), "milliliter", "milliliters", "millilitre", "millilitres", "mls")
        add(UnitInfo("l", Dimension.VOLUME, 1000.0), "liter", "liters", "litre", "litres")
        add(UnitInfo("g", Dimension.MASS, 1.0), "gram", "grams", "gr")
        add(UnitInfo("kg", Dimension.MASS, 1000.0), "kilogram", "kilograms", "kgs")
        add(UnitInfo("oz", Dimension.MASS, 28.3495), "ounce", "ounces")
        add(UnitInfo("lb", Dimension.MASS, 453.592), "lbs", "pound", "pounds")
        add(UnitInfo("", Dimension.COUNT, 1.0), "pc", "pcs", "piece", "pieces", "whole", "x")
    }

    /** Looks up a unit; unknown units (e.g. "clove", "pinch") are their own dimension keyed by name. */
    fun info(unit: String): UnitInfo {
        val key = unit.trim().lowercase().removeSuffix(".")
        return table[key] ?: UnitInfo(singular(key), Dimension.OTHER, 1.0)
    }

    private fun singular(word: String): String = when {
        word.endsWith("ches") || word.endsWith("shes") -> word.dropLast(2) // pinches -> pinch
        word.endsWith("s") && !word.endsWith("ss") && word.length > 3 -> word.dropLast(1) // cloves -> clove
        else -> word
    }

    /** True when amounts in [a] and [b] can be added together. */
    fun compatible(a: String, b: String): Boolean {
        val ia = info(a)
        val ib = info(b)
        if (ia.dimension != ib.dimension) return false
        return ia.dimension != Dimension.OTHER || ia.canonical == ib.canonical
    }

    fun convert(amount: Double, from: String, to: String): Double {
        val f = info(from)
        val t = info(to)
        require(compatible(from, to)) { "Cannot convert $from to $to" }
        return amount * f.toBase / t.toBase
    }
}
