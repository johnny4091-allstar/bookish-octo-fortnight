package com.example.cookbook.domain.usecase

import com.example.cookbook.domain.model.Ingredient
import com.example.cookbook.domain.util.Units

/**
 * Combines duplicate ingredients for a shopping list. Two lines merge when their names match
 * (case/whitespace/simple plural insensitive) and their units are compatible; compatible units
 * are converted into the unit of the first occurrence.
 */
object IngredientMerger {

    fun merge(items: List<Ingredient>): List<Ingredient> {
        val result = mutableListOf<Ingredient>()
        for (item in items) {
            if (item.name.isBlank()) continue
            val key = normalizeName(item.name)
            val index = result.indexOfFirst {
                normalizeName(it.name) == key && canCombine(it, item)
            }
            if (index < 0) {
                result += item.copy(name = item.name.trim(), unit = item.unit.trim())
            } else {
                result[index] = combine(result[index], item)
            }
        }
        return result
    }

    fun normalizeName(name: String): String {
        val n = name.trim().lowercase().replace(Regex("\\s+"), " ")
        return when {
            n.endsWith("oes") -> n.dropLast(2) // tomatoes -> tomato
            n.endsWith("ies") && n.length > 4 -> n.dropLast(3) + "y" // berries -> berry
            n.endsWith("s") && !n.endsWith("ss") && n.length > 3 -> n.dropLast(1)
            else -> n
        }
    }

    private fun canCombine(a: Ingredient, b: Ingredient): Boolean =
        a.amount == null || b.amount == null || Units.compatible(a.unit, b.unit)

    private fun combine(existing: Ingredient, incoming: Ingredient): Ingredient = when {
        existing.amount == null && incoming.amount == null -> existing
        existing.amount == null -> existing.copy(amount = incoming.amount, unit = incoming.unit.trim())
        incoming.amount == null -> existing
        else -> existing.copy(
            amount = existing.amount + Units.convert(incoming.amount, incoming.unit, existing.unit),
        )
    }
}
