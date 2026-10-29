package com.example.cookbook.ui.recipes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.example.cookbook.data.io.FileStore
import com.example.cookbook.domain.model.Ingredient
import com.example.cookbook.domain.model.MealPlanEntry
import com.example.cookbook.domain.model.MealSlot
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.repository.MealPlanRepository
import com.example.cookbook.domain.repository.RecipeRepository
import com.example.cookbook.domain.usecase.AddRecipeToShoppingListUseCase
import com.example.cookbook.domain.usecase.ServingsScaler
import com.example.cookbook.ui.navigation.RecipeDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

sealed interface RecipeDetailUiState {
    data object Loading : RecipeDetailUiState
    data object NotFound : RecipeDetailUiState
    data class Error(val message: String) : RecipeDetailUiState
    data class Loaded(
        val recipe: Recipe,
        val servings: Int,
        val scaledIngredients: List<Ingredient>,
    ) : RecipeDetailUiState
}

sealed interface RecipeDetailEvent {
    data class Message(val text: String) : RecipeDetailEvent
    data object Deleted : RecipeDetailEvent
}

@HiltViewModel
class RecipeDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val recipes: RecipeRepository,
    private val mealPlan: MealPlanRepository,
    private val addToShopping: AddRecipeToShoppingListUseCase,
    private val files: FileStore,
) : ViewModel() {

    private val recipeId = savedStateHandle.toRoute<RecipeDetailRoute>().id
    // null = use the recipe's own servings
    private val servingsOverride = MutableStateFlow<Int?>(null)
    private val events = Channel<RecipeDetailEvent>(Channel.BUFFERED)
    val eventFlow: Flow<RecipeDetailEvent> = events.receiveAsFlow()
    private var deleting = false

    val uiState: StateFlow<RecipeDetailUiState> =
        combine(recipes.observeRecipe(recipeId), servingsOverride) { recipe, override ->
            when {
                recipe == null -> if (deleting) RecipeDetailUiState.Loading else RecipeDetailUiState.NotFound
                else -> {
                    val servings = override ?: recipe.servings
                    RecipeDetailUiState.Loaded(
                        recipe = recipe,
                        servings = servings,
                        scaledIngredients = ServingsScaler.scale(recipe.ingredients, recipe.servings, servings),
                    )
                }
            }
        }
            .catch { emit(RecipeDetailUiState.Error(it.message ?: "Couldn't load recipe")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecipeDetailUiState.Loading)

    private val loaded get() = uiState.value as? RecipeDetailUiState.Loaded

    fun setServings(servings: Int) {
        servingsOverride.value = servings.coerceIn(1, 100)
    }

    fun toggleFavorite() {
        val recipe = loaded?.recipe ?: return
        viewModelScope.launch { recipes.setFavorite(recipe.id, !recipe.isFavorite) }
    }

    fun addToShoppingList() {
        val state = loaded ?: return
        viewModelScope.launch {
            addToShopping(state.recipe.id, state.servings)
            events.send(RecipeDetailEvent.Message("Added ${state.scaledIngredients.size} ingredients to your shopping list"))
        }
    }

    fun addToMealPlan(date: LocalDate, slot: MealSlot) {
        val state = loaded ?: return
        viewModelScope.launch {
            mealPlan.add(MealPlanEntry(date = date, slot = slot, recipeId = state.recipe.id, servings = state.servings))
            events.send(
                RecipeDetailEvent.Message(
                    "Planned for ${slot.label.lowercase()} on ${date.format(DateTimeFormatter.ofPattern("EEEE d MMM"))}",
                ),
            )
        }
    }

    fun delete() {
        val recipe = loaded?.recipe ?: return
        deleting = true
        viewModelScope.launch {
            recipes.delete(recipe.id)
            files.deletePhoto(recipe.photoUri)
            events.send(RecipeDetailEvent.Deleted)
        }
    }
}
