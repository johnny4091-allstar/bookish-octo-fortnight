package com.example.cookbook.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class MessagesRequest(
    val model: String,
    @SerialName("max_tokens") val maxTokens: Int,
    val system: String,
    val messages: List<MessageParam>,
    @SerialName("output_config") val outputConfig: OutputConfig? = null,
    /** Server-side refusal fallback ("default" routes by refusal category); omitted when null. */
    val fallbacks: String? = null,
)

@Serializable
data class MessageParam(val role: String, val content: String)

@Serializable
data class OutputConfig(val format: OutputFormat)

@Serializable
data class OutputFormat(val type: String = "json_schema", val schema: JsonObject)

@Serializable
data class MessagesResponse(
    val id: String? = null,
    val model: String? = null,
    val content: List<ContentBlock> = emptyList(),
    @SerialName("stop_reason") val stopReason: String? = null,
)

@Serializable
data class ContentBlock(val type: String, val text: String? = null)

@Serializable
data class ErrorEnvelope(val error: ErrorBody? = null)

@Serializable
data class ErrorBody(val type: String? = null, val message: String? = null)

/** Shapes the model is asked to produce (see [AiSchemas]). */
@Serializable
data class AiRecipesDto(val recipes: List<AiRecipeDto> = emptyList())

@Serializable
data class AiRecipeDto(
    val title: String = "",
    val description: String = "",
    val servings: Int = 0,
    val prepMinutes: Int = 0,
    val cookMinutes: Int = 0,
    val tags: List<String> = emptyList(),
    val ingredients: List<AiIngredientDto> = emptyList(),
    val steps: List<AiStepDto> = emptyList(),
)

@Serializable
data class AiIngredientDto(val name: String = "", val amount: Double? = null, val unit: String = "")

@Serializable
data class AiStepDto(val text: String = "", val timerSeconds: Int? = null)

@Serializable
data class AiMealPlanDto(val entries: List<AiMealPlanEntryDto> = emptyList())

@Serializable
data class AiMealPlanEntryDto(
    val dayIndex: Int = -1,
    val slot: String = "",
    val recipeId: Long = -1,
    val servings: Int = 0,
)
