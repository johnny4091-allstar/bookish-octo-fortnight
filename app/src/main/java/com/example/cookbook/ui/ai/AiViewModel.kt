package com.example.cookbook.ui.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cookbook.domain.model.AiError
import com.example.cookbook.domain.model.MealPlanEntry
import com.example.cookbook.domain.model.MealPlanSuggestion
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.SuggestionRequest
import com.example.cookbook.domain.repository.AiRepository
import com.example.cookbook.domain.repository.MealPlanRepository
import com.example.cookbook.domain.repository.RecipeRepository
import com.example.cookbook.domain.repository.SettingsRepository
import com.example.cookbook.domain.util.Dates
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

sealed interface AiResultState<out T> {
    data object Idle : AiResultState<Nothing>
    data object Loading : AiResultState<Nothing>
    data class Error(val message: String, val needsSettings: Boolean) : AiResultState<Nothing>
    data class Success<T>(val data: T) : AiResultState<T>
}

data class SuggestForm(
    val ingredients: String = "",
    val preferences: String = "",
    val maxMinutes: String = "",
    val servings: Int = 2,
    val maxMinutesError: String? = null,
)

data class PlanForm(
    val preferences: String = "",
    val servings: Int = 2,
    val nextWeek: Boolean = false,
)

data class PlanPreviewItem(val suggestion: MealPlanSuggestion, val recipeTitle: String)

data class AiUiState(
    val form: SuggestForm = SuggestForm(),
    val suggestions: AiResultState<List<Recipe>> = AiResultState.Idle,
    /** Index in the current suggestion list -> saved recipe id. */
    val savedIds: Map<Int, Long> = emptyMap(),
    val planForm: PlanForm = PlanForm(),
    val plan: AiResultState<List<PlanPreviewItem>> = AiResultState.Idle,
    val savedRecipeCount: Int = 0,
)

sealed interface AiEvent {
    data class Saved(val title: String, val id: Long) : AiEvent
    data class Message(val text: String) : AiEvent
    data object PlanApplied : AiEvent
}

@HiltViewModel
class AiViewModel @Inject constructor(
    private val ai: AiRepository,
    private val recipes: RecipeRepository,
    private val mealPlan: MealPlanRepository,
    settings: SettingsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(AiUiState())
    val state: StateFlow<AiUiState> = _state.asStateFlow()
    private val events = Channel<AiEvent>(Channel.BUFFERED)
    val eventFlow: Flow<AiEvent> = events.receiveAsFlow()
    private var suggestJob: Job? = null
    private var planJob: Job? = null

    val hasApiKey: StateFlow<Boolean> = settings.settings.map { it.hasApiKey }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    init {
        viewModelScope.launch {
            val prefs = settings.settings.first().dietaryPreferences
            _state.update {
                it.copy(
                    form = it.form.copy(preferences = it.form.preferences.ifEmpty { prefs }),
                    planForm = it.planForm.copy(preferences = it.planForm.preferences.ifEmpty { prefs }),
                )
            }
        }
        viewModelScope.launch {
            recipes.observeRecipes("").collect { list -> _state.update { it.copy(savedRecipeCount = list.size) } }
        }
    }

    fun updateForm(transform: (SuggestForm) -> SuggestForm) = _state.update { it.copy(form = transform(it.form)) }
    fun updatePlanForm(transform: (PlanForm) -> PlanForm) = _state.update { it.copy(planForm = transform(it.planForm)) }

    fun suggest() {
        val form = _state.value.form
        val minutesText = form.maxMinutes.trim()
        val maxMinutes = minutesText.toIntOrNull()
        if (minutesText.isNotEmpty() && (maxMinutes == null || maxMinutes !in 5..1440)) {
            updateForm { it.copy(maxMinutesError = "Enter 5–1440 minutes, or leave blank") }
            return
        }
        val request = SuggestionRequest(
            ingredientsOnHand = form.ingredients.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() },
            dietaryPreferences = form.preferences,
            maxTotalMinutes = maxMinutes,
            servings = form.servings,
        )
        suggestJob?.cancel()
        _state.update { it.copy(suggestions = AiResultState.Loading, savedIds = emptyMap()) }
        suggestJob = viewModelScope.launch {
            val result = ai.suggestRecipes(request)
            _state.update {
                it.copy(
                    suggestions = result.fold(
                        onSuccess = { list -> AiResultState.Success(list) },
                        onFailure = { e -> e.toErrorState() },
                    ),
                )
            }
        }
    }

    fun save(index: Int) {
        val list = (_state.value.suggestions as? AiResultState.Success)?.data ?: return
        val recipe = list.getOrNull(index) ?: return
        if (index in _state.value.savedIds) return
        viewModelScope.launch {
            val id = recipes.save(recipe)
            _state.update { it.copy(savedIds = it.savedIds + (index to id)) }
            events.send(AiEvent.Saved(recipe.title, id))
        }
    }

    fun suggestPlan() {
        val form = _state.value.planForm
        planJob?.cancel()
        _state.update { it.copy(plan = AiResultState.Loading) }
        planJob = viewModelScope.launch {
            val all = recipes.getAll()
            val titles = all.associate { it.id to it.title }
            val result = ai.suggestMealPlan(all, form.preferences, form.servings)
            _state.update {
                it.copy(
                    plan = result.fold(
                        onSuccess = { entries ->
                            AiResultState.Success(entries.map { e -> PlanPreviewItem(e, titles[e.recipeId].orEmpty()) })
                        },
                        onFailure = { e -> e.toErrorState() },
                    ),
                )
            }
        }
    }

    fun applyPlan() {
        val items = (_state.value.plan as? AiResultState.Success)?.data ?: return
        val start = Dates.weekStart(LocalDate.now()).let { if (_state.value.planForm.nextWeek) it.plusWeeks(1) else it }
        viewModelScope.launch {
            items.forEach { item ->
                val s = item.suggestion
                mealPlan.add(
                    MealPlanEntry(
                        date = start.plusDays(s.dayIndex.toLong()),
                        slot = s.slot,
                        recipeId = s.recipeId,
                        servings = s.servings,
                    ),
                )
            }
            _state.update { it.copy(plan = AiResultState.Idle) }
            events.send(AiEvent.PlanApplied)
        }
    }

    fun clearPlan() = _state.update { it.copy(plan = AiResultState.Idle) }

    private fun Throwable.toErrorState(): AiResultState.Error {
        val needsSettings = this is AiError.MissingApiKey || this is AiError.InvalidApiKey || this is AiError.ModelNotFound
        return AiResultState.Error(message ?: "Something went wrong", needsSettings)
    }
}
