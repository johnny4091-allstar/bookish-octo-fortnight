package com.example.cookbook.ui.cooking

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.example.cookbook.domain.model.Ingredient
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.repository.RecipeRepository
import com.example.cookbook.domain.usecase.ServingsScaler
import com.example.cookbook.ui.navigation.CookingRoute
import com.example.cookbook.work.TimerWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StepTimer(val endAtMillis: Long, val totalSeconds: Int)

data class CookingUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val recipe: Recipe? = null,
    val servings: Int = 1,
    val ingredients: List<Ingredient> = emptyList(),
    /** Running timers keyed by step index. */
    val timers: Map<Int, StepTimer> = emptyMap(),
    val nowMillis: Long = System.currentTimeMillis(),
) {
    fun remainingSeconds(step: Int): Long? =
        timers[step]?.let { ((it.endAtMillis - nowMillis + 999) / 1000).coerceAtLeast(0) }
}

@HiltViewModel
class CookingViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val recipes: RecipeRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<CookingRoute>()
    private val _state = MutableStateFlow(CookingUiState(servings = route.servings))
    val state: StateFlow<CookingUiState> = _state.asStateFlow()
    private var ticker: Job? = null

    init {
        viewModelScope.launch {
            val recipe = recipes.getRecipe(route.id)
            _state.update {
                if (recipe == null) {
                    it.copy(isLoading = false, error = "Recipe not found")
                } else {
                    it.copy(
                        isLoading = false,
                        recipe = recipe,
                        ingredients = ServingsScaler.scale(recipe.ingredients, recipe.servings, route.servings.coerceAtLeast(1)),
                    )
                }
            }
        }
    }

    fun startTimer(stepIndex: Int) {
        val recipe = _state.value.recipe ?: return
        val seconds = recipe.steps.getOrNull(stepIndex)?.timerSeconds ?: return
        TimerWorker.schedule(context, recipe.id, stepIndex, seconds.toLong(), recipe.title)
        val now = System.currentTimeMillis()
        _state.update {
            it.copy(timers = it.timers + (stepIndex to StepTimer(now + seconds * 1000L, seconds)), nowMillis = now)
        }
        ensureTicker()
    }

    fun cancelTimer(stepIndex: Int) {
        val recipe = _state.value.recipe ?: return
        TimerWorker.cancel(context, recipe.id, stepIndex)
        _state.update { it.copy(timers = it.timers - stepIndex) }
    }

    fun dismissFinished(stepIndex: Int) {
        _state.update { it.copy(timers = it.timers - stepIndex) }
    }

    private fun ensureTicker() {
        if (ticker?.isActive == true) return
        ticker = viewModelScope.launch {
            while (isActive && _state.value.timers.isNotEmpty()) {
                _state.update { it.copy(nowMillis = System.currentTimeMillis()) }
                delay(250)
            }
        }
    }

    override fun onCleared() {
        // Timers keep running in WorkManager so the notification still fires after leaving cooking mode.
        ticker?.cancel()
    }
}
