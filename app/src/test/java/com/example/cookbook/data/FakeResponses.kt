package com.example.cookbook.data

object FakeResponses {
    val THREE_RECIPES = """
        {"recipes":[
          {"title":"Lemon Herb Chicken","description":"Bright and quick.","servings":4,"prepMinutes":10,"cookMinutes":25,
           "tags":["Dinner"],
           "ingredients":[{"name":"chicken thighs","amount":500,"unit":"g"},{"name":"lemon","amount":1,"unit":""},
                          {"name":"salt","amount":0,"unit":""}],
           "steps":[{"text":"Season the chicken.","timerSeconds":0},{"text":"Roast until golden.","timerSeconds":1500}]},
          {"title":"Spinach Rice","description":"","servings":4,"prepMinutes":5,"cookMinutes":20,"tags":[],
           "ingredients":[{"name":"rice","amount":1.5,"unit":"cup"}],
           "steps":[{"text":"Cook rice.","timerSeconds":1080}]},
          {"title":"Garlic Greens","description":"Side dish","servings":4,"prepMinutes":5,"cookMinutes":5,"tags":["Side"],
           "ingredients":[{"name":"spinach","amount":300,"unit":"g"}],
           "steps":[{"text":"Wilt the spinach.","timerSeconds":0}]}
        ]}
    """.trimIndent()
}
