package com.example.cookbook.domain.model

data class SuggestionRequest(
    val ingredientsOnHand: List<String>,
    val dietaryPreferences: String,
    val maxTotalMinutes: Int?,
    val servings: Int,
)

data class MealPlanSuggestion(
    val dayIndex: Int,
    val slot: MealSlot,
    val recipeId: Long,
    val servings: Int,
)

/** Failures from the AI feature, each mapped to a message the user can act on. */
sealed class AiError(override val message: String) : Exception(message) {
    data object MissingApiKey : AiError("Add your Anthropic API key in Settings to use AI suggestions.")
    data object NoNetwork : AiError("You're offline. Connect to the internet and try again.")
    data object Timeout : AiError("The request took too long. Please try again.")
    data object InvalidApiKey : AiError("Your API key was rejected. Check it in Settings.")
    data class RateLimited(val retryAfterSeconds: Long?) : AiError(
        if (retryAfterSeconds != null) "Rate limit reached. Try again in about $retryAfterSeconds seconds."
        else "Rate limit reached. Please wait a moment and try again.",
    )
    data object Overloaded : AiError("The AI service is busy right now. Please try again shortly.")
    data class ModelNotFound(val model: String) : AiError("Model \"$model\" wasn't found. Check the model name in Settings.")
    data class BadRequest(val detail: String) : AiError("The request was rejected: $detail")
    data class Server(val status: Int) : AiError("The AI service had a problem (HTTP $status). Please try again.")
    data object Refused : AiError("The AI declined this request. Try rephrasing your preferences.")
    data class MalformedResponse(val detail: String) : AiError("The AI returned an unexpected response ($detail). Please try again.")
    data class Unknown(val detail: String) : AiError("Something went wrong: $detail")
}
