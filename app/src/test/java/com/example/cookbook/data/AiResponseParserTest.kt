package com.example.cookbook.data

import com.example.cookbook.data.remote.AiResponseParser
import com.example.cookbook.data.remote.ContentBlock
import com.example.cookbook.data.remote.MessagesResponse
import com.example.cookbook.domain.model.AiError
import com.example.cookbook.domain.model.MealSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AiResponseParserTest {

    private fun response(text: String, stop: String = "end_turn") = MessagesResponse(
        content = listOf(ContentBlock(type = "thinking"), ContentBlock(type = "text", text = text)),
        stopReason = stop,
    )

    private inline fun <reified E : AiError> assertFails(block: () -> Unit) {
        try {
            block()
            fail("Expected ${E::class.simpleName}")
        } catch (e: AiError) {
            assertTrue("Got $e", e is E)
        }
    }

    @Test
    fun parsesStructuredRecipes() {
        val recipes = AiResponseParser.parseRecipes(response(FakeResponses.THREE_RECIPES))
        assertEquals(3, recipes.size)
        val first = recipes[0]
        assertEquals("Lemon Herb Chicken", first.title)
        assertEquals(4, first.servings)
        assertEquals(500.0, first.ingredients[0].amount!!, 1e-9)
        assertNull("amount 0 means unquantified", first.ingredients[2].amount)
        assertEquals(1500, first.steps[1].timerSeconds)
        assertNull("timer 0 means no timer", first.steps[0].timerSeconds)
        assertTrue(first.tags.contains("AI"))
        assertEquals(0L, first.id)
    }

    @Test
    fun toleratesCodeFencesAndProse() {
        val text = "Here you go:\n```json\n${FakeResponses.THREE_RECIPES}\n```\nEnjoy!"
        assertEquals(3, AiResponseParser.parseRecipes(response(text)).size)
    }

    @Test
    fun capsAtThreeAndSkipsInvalidRecipes() {
        val json = """{"recipes":[
            {"title":"","ingredients":[{"name":"x","amount":1,"unit":""}],"steps":[{"text":"y","timerSeconds":0}]},
            {"title":"No steps","ingredients":[{"name":"x","amount":1,"unit":""}],"steps":[]},
            {"title":"A","servings":2,"ingredients":[{"name":"x","amount":1,"unit":""}],"steps":[{"text":"y","timerSeconds":0}]},
            {"title":"B","servings":2,"ingredients":[{"name":"x","amount":1,"unit":""}],"steps":[{"text":"y","timerSeconds":0}]},
            {"title":"C","servings":0,"ingredients":[{"name":"x","amount":1,"unit":""}],"steps":[{"text":"y","timerSeconds":0}]},
            {"title":"D","servings":2,"ingredients":[{"name":"x","amount":1,"unit":""}],"steps":[{"text":"y","timerSeconds":0}]}
        ]}"""
        val recipes = AiResponseParser.parseRecipes(response(json))
        assertEquals(listOf("A", "B", "C"), recipes.map { it.title })
        assertEquals(1, recipes[2].servings)
    }

    @Test
    fun malformedJsonIsReported() {
        assertFails<AiError.MalformedResponse> { AiResponseParser.parseRecipes(response("""{"recipes": [ {"title": "x", """)) }
        assertFails<AiError.MalformedResponse> { AiResponseParser.parseRecipes(response("I can't help with JSON today")) }
        assertFails<AiError.MalformedResponse> { AiResponseParser.parseRecipes(response("""{"recipes": "nope"}""")) }
        assertFails<AiError.MalformedResponse> { AiResponseParser.parseRecipes(response("""{"recipes": []}""")) }
        assertFails<AiError.MalformedResponse> { AiResponseParser.parseRecipes(MessagesResponse(content = emptyList())) }
    }

    @Test
    fun stopReasonsAreReported() {
        assertFails<AiError.Refused> { AiResponseParser.parseRecipes(response("", stop = "refusal")) }
        assertFails<AiError.MalformedResponse> {
            AiResponseParser.parseRecipes(response(FakeResponses.THREE_RECIPES, stop = "max_tokens"))
        }
    }

    @Test
    fun parsesMealPlanAndDropsInvalidEntries() {
        val json = """{"entries":[
            {"dayIndex":0,"slot":"DINNER","recipeId":1,"servings":2},
            {"dayIndex":0,"slot":"dinner","recipeId":2,"servings":2},
            {"dayIndex":1,"slot":"BREAKFAST","recipeId":2,"servings":0},
            {"dayIndex":7,"slot":"LUNCH","recipeId":1,"servings":2},
            {"dayIndex":2,"slot":"BRUNCH","recipeId":1,"servings":2},
            {"dayIndex":3,"slot":"LUNCH","recipeId":99,"servings":2}
        ]}"""
        val plan = AiResponseParser.parseMealPlan(response(json), validRecipeIds = setOf(1, 2), defaultServings = 3)
        assertEquals(2, plan.size)
        assertEquals(MealSlot.DINNER, plan[0].slot)
        assertEquals(1L, plan[0].recipeId)
        assertEquals(MealSlot.BREAKFAST, plan[1].slot)
        assertEquals(3, plan[1].servings)
    }

    @Test
    fun emptyMealPlanIsMalformed() {
        assertFails<AiError.MalformedResponse> {
            AiResponseParser.parseMealPlan(response("""{"entries":[]}"""), setOf(1), 2)
        }
    }
}
