package com.example.cookbook.data.seed

import com.example.cookbook.domain.model.Ingredient
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.Step

object SampleRecipes {
    val all: List<Recipe> = listOf(
        Recipe(
            title = "Classic Pancakes",
            description = "Fluffy weekend pancakes.",
            servings = 4, prepMinutes = 10, cookMinutes = 15,
            tags = listOf("Breakfast", "Vegetarian"),
            ingredients = listOf(
                Ingredient("flour", 1.5, "cup"),
                Ingredient("milk", 1.25, "cup"),
                Ingredient("egg", 1.0, ""),
                Ingredient("sugar", 1.0, "tbsp"),
                Ingredient("baking powder", 3.5, "tsp"),
                Ingredient("butter, melted", 3.0, "tbsp"),
                Ingredient("salt", null, "pinch"),
            ),
            steps = listOf(
                Step("Whisk flour, sugar, baking powder and salt in a large bowl."),
                Step("Make a well in the centre, pour in milk, egg and melted butter; mix until just smooth."),
                Step("Rest the batter.", timerSeconds = 300),
                Step("Heat a lightly oiled pan over medium-high heat. Pour about 1/4 cup batter per pancake."),
                Step("Cook until bubbles form, flip and brown the other side.", timerSeconds = 120),
            ),
        ),
        Recipe(
            title = "Spaghetti Aglio e Olio",
            description = "Garlic, olive oil and chilli — ready in 20 minutes.",
            servings = 2, prepMinutes = 5, cookMinutes = 15,
            tags = listOf("Dinner", "Pasta", "Vegan", "Quick"),
            ingredients = listOf(
                Ingredient("spaghetti", 200.0, "g"),
                Ingredient("olive oil", 4.0, "tbsp"),
                Ingredient("garlic", 4.0, "clove"),
                Ingredient("chilli flakes", 0.5, "tsp"),
                Ingredient("parsley, chopped", 2.0, "tbsp"),
                Ingredient("salt", null, ""),
            ),
            steps = listOf(
                Step("Boil the spaghetti in well-salted water until al dente.", timerSeconds = 540),
                Step("Meanwhile, thinly slice the garlic and warm it gently in the olive oil with the chilli until golden."),
                Step("Reserve a cup of pasta water, drain, and toss the pasta in the garlic oil with a splash of the water."),
                Step("Finish with parsley and serve immediately."),
            ),
        ),
        Recipe(
            title = "Chicken Stir-Fry",
            description = "Weeknight stir-fry with crisp vegetables.",
            servings = 4, prepMinutes = 15, cookMinutes = 10,
            tags = listOf("Dinner", "Quick"),
            ingredients = listOf(
                Ingredient("chicken breast", 500.0, "g"),
                Ingredient("bell pepper", 2.0, ""),
                Ingredient("broccoli", 1.0, "head"),
                Ingredient("soy sauce", 3.0, "tbsp"),
                Ingredient("garlic", 2.0, "clove"),
                Ingredient("ginger, grated", 1.0, "tbsp"),
                Ingredient("vegetable oil", 2.0, "tbsp"),
                Ingredient("rice", 1.5, "cup"),
            ),
            steps = listOf(
                Step("Cook the rice according to the packet.", timerSeconds = 900),
                Step("Slice chicken and vegetables into bite-sized pieces."),
                Step("Stir-fry chicken in hot oil until cooked through.", timerSeconds = 300),
                Step("Add garlic, ginger and vegetables; stir-fry 3 minutes.", timerSeconds = 180),
                Step("Add soy sauce, toss and serve over rice."),
            ),
        ),
        Recipe(
            title = "Greek Salad",
            description = "Fresh, crunchy and no cooking required.",
            servings = 2, prepMinutes = 15, cookMinutes = 0,
            tags = listOf("Lunch", "Vegetarian", "Salad", "Quick"),
            ingredients = listOf(
                Ingredient("tomatoes", 3.0, ""),
                Ingredient("cucumber", 1.0, ""),
                Ingredient("red onion", 0.5, ""),
                Ingredient("feta", 150.0, "g"),
                Ingredient("kalamata olives", 0.5, "cup"),
                Ingredient("olive oil", 3.0, "tbsp"),
                Ingredient("dried oregano", 1.0, "tsp"),
            ),
            steps = listOf(
                Step("Chop tomatoes and cucumber into chunks; thinly slice the onion."),
                Step("Combine in a bowl with the olives."),
                Step("Top with feta, drizzle with olive oil and sprinkle with oregano."),
            ),
        ),
        Recipe(
            title = "Banana Bread",
            description = "Moist loaf that uses up ripe bananas.",
            servings = 8, prepMinutes = 15, cookMinutes = 60,
            tags = listOf("Baking", "Snack", "Vegetarian"),
            isFavorite = true,
            ingredients = listOf(
                Ingredient("ripe bananas", 3.0, ""),
                Ingredient("butter, melted", 75.0, "g"),
                Ingredient("sugar", 0.75, "cup"),
                Ingredient("egg", 1.0, ""),
                Ingredient("vanilla extract", 1.0, "tsp"),
                Ingredient("baking soda", 1.0, "tsp"),
                Ingredient("flour", 1.5, "cup"),
                Ingredient("salt", null, "pinch"),
            ),
            steps = listOf(
                Step("Preheat the oven to 175°C (350°F) and grease a loaf tin."),
                Step("Mash the bananas, then stir in the melted butter."),
                Step("Mix in sugar, egg and vanilla, then baking soda and salt."),
                Step("Fold in the flour until just combined and pour into the tin."),
                Step("Bake until a skewer comes out clean.", timerSeconds = 3600),
                Step("Cool in the tin for 10 minutes before turning out.", timerSeconds = 600),
            ),
        ),
    )
}
