package com.example.cookbook.ui.planner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cookbook.domain.model.MealPlanEntry
import com.example.cookbook.domain.model.MealSlot
import com.example.cookbook.domain.model.PlannedMeal
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.repository.MealPlanRepository
import com.example.cookbook.domain.repository.RecipeRepository
import com.example.cookbook.domain.usecase.AddMealPlanToShoppingListUseCase
import com.example.cookbook.domain.util.Dates
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class DayPlan(val date: LocalDate, val meals: Map<MealSlot, List<PlannedMeal>>) {
    val isEmpty: Boolean get() = meals.values.all { it.isEmpty() }
}

data class PlannerUiState(
    val weekStart: LocalDate,
    val days: List<DayPlan> = emptyList(),
    val recipes: List<Recipe> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
) {
    val weekIsEmpty: Boolean get() = days.all { it.isEmpty }
}

@HiltViewModel
class PlannerViewModel @Inject constructor(
    private val mealPlan: MealPlanRepository,
    recipes: RecipeRepository,
    private val addWeekToShopping: AddMealPlanToShoppingListUseCase,
) : ViewModel() {

    private val weekStart = MutableStateFlow(Dates.weekStart(LocalDate.now()))
    private val events = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = events.receiveAsFlow()

    private val weekMeals = weekStart.flatMapLatest { start ->
        mealPlan.observeRange(start, start.plusDays(6)).map { start to it }
    }

    val state: StateFlow<PlannerUiState> =
        combine(weekMeals, recipes.observeRecipes("")) { (start, meals), allRecipes ->
            val byDate = meals.groupBy { it.entry.date }
            PlannerUiState(
                weekStart = start,
                days = Dates.weekDays(start).map { date ->
                    val dayMeals = byDate[date].orEmpty()
                    DayPlan(date, MealSlot.entries.associateWith { slot -> dayMeals.filter { it.entry.slot == slot } })
                },
                recipes = allRecipes,
                isLoading = false,
            )
        }
            .catch { emit(PlannerUiState(weekStart.value, isLoading = false, error = it.message ?: "Couldn't load the plan")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlannerUiState(weekStart.value))

    fun previousWeek() { weekStart.value = weekStart.value.minusWeeks(1) }
    fun nextWeek() { weekStart.value = weekStart.value.plusWeeks(1) }
    fun thisWeek() { weekStart.value = Dates.weekStart(LocalDate.now()) }

    fun assign(date: LocalDate, slot: MealSlot, recipe: Recipe) = viewModelScope.launch {
        mealPlan.add(MealPlanEntry(date = date, slot = slot, recipeId = recipe.id, servings = recipe.servings))
    }

    fun move(meal: PlannedMeal, date: LocalDate, slot: MealSlot) = viewModelScope.launch {
        mealPlan.move(meal.entry.id, date, slot)
    }

    fun setServings(meal: PlannedMeal, servings: Int) = viewModelScope.launch {
        mealPlan.updateServings(meal.entry.id, servings)
    }

    fun remove(meal: PlannedMeal) = viewModelScope.launch { mealPlan.remove(meal.entry.id) }

    fun copyDayForward(date: LocalDate) = viewModelScope.launch {
        mealPlan.copyDay(date, date.plusDays(1))
        events.send("Copied to ${date.plusDays(1).dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }}")
    }

    fun copyWeekForward() = viewModelScope.launch {
        val start = weekStart.value
        mealPlan.copyWeek(start, start.plusWeeks(1))
        events.send("Week copied to next week")
    }

    fun addWeekToShoppingList() = viewModelScope.launch {
        val start = weekStart.value
        val count = addWeekToShopping(start, start.plusDays(6))
        events.send(if (count == 0) "Nothing planned this week" else "Added $count items to your shopping list")
    }
}
