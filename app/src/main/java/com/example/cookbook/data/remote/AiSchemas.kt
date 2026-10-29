package com.example.cookbook.data.remote

import com.example.cookbook.domain.model.MealSlot
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** JSON Schemas for structured outputs; field names match [AiRecipeDto] / [AiMealPlanDto]. */
object AiSchemas {

    private fun JsonObjectBuilder.objectType(required: List<String>, props: JsonObjectBuilder.() -> Unit) {
        put("type", "object")
        putJsonObject("properties", props)
        putJsonArray("required") { required.forEach { add(it) } }
        put("additionalProperties", false)
    }

    private fun JsonObjectBuilder.prop(name: String, type: String, description: String? = null) {
        putJsonObject(name) {
            put("type", type)
            if (description != null) put("description", description)
        }
    }

    private val recipeSchema: JsonObject = buildJsonObject {
        objectType(
            listOf("title", "description", "servings", "prepMinutes", "cookMinutes", "tags", "ingredients", "steps"),
        ) {
            prop("title", "string")
            prop("description", "string", "One or two sentences")
            prop("servings", "integer")
            prop("prepMinutes", "integer")
            prop("cookMinutes", "integer")
            putJsonObject("tags") {
                put("type", "array")
                putJsonObject("items") { put("type", "string") }
            }
            putJsonObject("ingredients") {
                put("type", "array")
                putJsonObject("items") {
                    objectType(listOf("name", "amount", "unit")) {
                        prop("name", "string")
                        prop("amount", "number", "Quantity for the given servings; 0 if unquantified (e.g. to taste)")
                        prop("unit", "string", "e.g. g, kg, ml, l, tsp, tbsp, cup, clove; empty string for whole items")
                    }
                }
            }
            putJsonObject("steps") {
                put("type", "array")
                putJsonObject("items") {
                    objectType(listOf("text", "timerSeconds")) {
                        prop("text", "string")
                        prop("timerSeconds", "integer", "Duration if the step involves waiting or cooking for a set time, else 0")
                    }
                }
            }
        }
    }

    val recipes: JsonObject = buildJsonObject {
        objectType(listOf("recipes")) {
            putJsonObject("recipes") {
                put("type", "array")
                put("items", recipeSchema)
            }
        }
    }

    val mealPlan: JsonObject = buildJsonObject {
        objectType(listOf("entries")) {
            putJsonObject("entries") {
                put("type", "array")
                putJsonObject("items") {
                    objectType(listOf("dayIndex", "slot", "recipeId", "servings")) {
                        prop("dayIndex", "integer", "0 = Monday … 6 = Sunday")
                        putJsonObject("slot") {
                            put("type", "string")
                            putJsonArray("enum") { MealSlot.entries.forEach { add(it.name) } }
                        }
                        prop("recipeId", "integer", "Must be one of the provided recipe ids")
                        prop("servings", "integer")
                    }
                }
            }
        }
    }
}
