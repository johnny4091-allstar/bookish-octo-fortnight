package com.example.cookbook.ui.recipes

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.example.cookbook.data.io.FileStore
import com.example.cookbook.domain.model.Ingredient
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.Step
import com.example.cookbook.domain.repository.RecipeRepository
import com.example.cookbook.domain.usecase.RecipeValidator
import com.example.cookbook.domain.util.AmountFormatter
import com.example.cookbook.ui.navigation.RecipeEditRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject
import kotlin.math.roundToInt

data class IngredientRow(
    val key: Long,
    val amount: String = "",
    val unit: String = "",
    val name: String = "",
    val amountError: String? = null,
)

data class StepRow(
    val key: Long,
    val text: String = "",
    val timerMinutes: String = "",
    val timerError: String? = null,
)

data class RecipeFormState(
    val isLoading: Boolean = true,
    val isNew: Boolean = true,
    val loadError: String? = null,
    val title: String = "",
    val description: String = "",
    val photoUri: String? = null,
    val servings: String = "2",
    val prepMinutes: String = "",
    val cookMinutes: String = "",
    val tags: String = "",
    val ingredients: List<IngredientRow> = emptyList(),
    val steps: List<StepRow> = emptyList(),
    val errors: RecipeValidator.Errors = RecipeValidator.Errors(),
    val isSaving: Boolean = false,
    val isDirty: Boolean = false,
)

sealed interface RecipeEditEvent {
    data class Saved(val id: Long, val isNew: Boolean) : RecipeEditEvent
    data class Message(val text: String) : RecipeEditEvent
}

@HiltViewModel
class RecipeEditViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val recipes: RecipeRepository,
    private val files: FileStore,
) : ViewModel() {

    private val recipeId = savedStateHandle.toRoute<RecipeEditRoute>().id
    private var original: Recipe? = null
    private var nextKey = 0L
    private val _state = MutableStateFlow(RecipeFormState())
    val state: StateFlow<RecipeFormState> = _state.asStateFlow()
    private val events = Channel<RecipeEditEvent>(Channel.BUFFERED)
    val eventFlow: Flow<RecipeEditEvent> = events.receiveAsFlow()

    init {
        if (recipeId == 0L) {
            _state.value = RecipeFormState(
                isLoading = false,
                isNew = true,
                ingredients = listOf(IngredientRow(key())),
                steps = listOf(StepRow(key())),
            )
        } else {
            viewModelScope.launch {
                val recipe = recipes.getRecipe(recipeId)
                if (recipe == null) {
                    _state.value = RecipeFormState(isLoading = false, isNew = false, loadError = "Recipe not found")
                } else {
                    original = recipe
                    _state.value = recipe.toForm()
                }
            }
        }
    }

    private fun key() = nextKey++

    private fun Recipe.toForm() = RecipeFormState(
        isLoading = false,
        isNew = false,
        title = title,
        description = description,
        photoUri = photoUri,
        servings = servings.toString(),
        prepMinutes = prepMinutes.takeIf { it > 0 }?.toString().orEmpty(),
        cookMinutes = cookMinutes.takeIf { it > 0 }?.toString().orEmpty(),
        tags = tags.joinToString(", "),
        ingredients = ingredients.map {
            IngredientRow(key(), AmountFormatter.format(it.amount), it.unit, it.name)
        }.ifEmpty { listOf(IngredientRow(key())) },
        steps = steps.map { s ->
            StepRow(key(), s.text, s.timerSeconds?.let { AmountFormatter.format(it / 60.0) }.orEmpty())
        }.ifEmpty { listOf(StepRow(key())) },
    )

    private fun edit(block: (RecipeFormState) -> RecipeFormState) = _state.update { block(it).copy(isDirty = true) }

    fun onTitle(v: String) = edit { it.copy(title = v, errors = it.errors.copy(title = null)) }
    fun onDescription(v: String) = edit { it.copy(description = v) }
    fun onServings(v: String) = edit { it.copy(servings = v.filter(Char::isDigit).take(3), errors = it.errors.copy(servings = null)) }
    fun onPrep(v: String) = edit { it.copy(prepMinutes = v.filter(Char::isDigit).take(4), errors = it.errors.copy(prep = null)) }
    fun onCook(v: String) = edit { it.copy(cookMinutes = v.filter(Char::isDigit).take(4), errors = it.errors.copy(cook = null)) }
    fun onTags(v: String) = edit { it.copy(tags = v) }

    fun onIngredientChange(row: IngredientRow) = edit { s ->
        s.copy(
            ingredients = s.ingredients.map { if (it.key == row.key) row.copy(amountError = null) else it },
            errors = s.errors.copy(ingredients = null),
        )
    }
    fun addIngredient() = edit { it.copy(ingredients = it.ingredients + IngredientRow(key())) }
    fun removeIngredient(key: Long) = edit { it.copy(ingredients = it.ingredients.filterNot { r -> r.key == key }) }

    fun onStepChange(row: StepRow) = edit { s ->
        s.copy(
            steps = s.steps.map { if (it.key == row.key) row.copy(timerError = null) else it },
            errors = s.errors.copy(steps = null),
        )
    }
    fun addStep() = edit { it.copy(steps = it.steps + StepRow(key())) }
    fun removeStep(key: Long) = edit { it.copy(steps = it.steps.filterNot { r -> r.key == key }) }
    fun moveStep(key: Long, delta: Int) = edit { s ->
        val list = s.steps.toMutableList()
        val i = list.indexOfFirst { it.key == key }
        val j = i + delta
        if (i < 0 || j !in list.indices) return@edit s
        list.add(j, list.removeAt(i))
        s.copy(steps = list)
    }

    fun onPhotoPicked(uri: Uri) = viewModelScope.launch {
        try {
            val stored = files.importPhoto(uri)
            replacePhoto(stored)
        } catch (e: IOException) {
            events.send(RecipeEditEvent.Message("Couldn't load that photo"))
        } catch (e: SecurityException) {
            events.send(RecipeEditEvent.Message("Couldn't load that photo"))
        }
    }

    /** Returns the content URI the camera app should write to. */
    fun prepareCameraPhoto(): Uri {
        val (contentUri, fileUri) = files.newCameraPhoto()
        savedStateHandle[PENDING_PHOTO] = fileUri
        return contentUri
    }

    fun onCameraResult(success: Boolean) {
        val pending = savedStateHandle.get<String>(PENDING_PHOTO) ?: return
        savedStateHandle.remove<String>(PENDING_PHOTO)
        if (success) replacePhoto(pending) else files.deletePhoto(pending)
    }

    fun removePhoto() = replacePhoto(null)

    private fun replacePhoto(uri: String?) {
        val previous = _state.value.photoUri
        // Keep the saved recipe's photo until the edit is saved; discard other temporary photos.
        if (previous != null && previous != original?.photoUri) files.deletePhoto(previous)
        edit { it.copy(photoUri = uri) }
    }

    fun discard() {
        val current = _state.value.photoUri
        if (current != null && current != original?.photoUri) files.deletePhoto(current)
    }

    fun save() {
        val s = _state.value
        if (s.isSaving || s.isLoading) return
        var rowErrors = false
        val ingredientRows = s.ingredients.map { row ->
            val amount = try {
                AmountFormatter.parse(row.amount)
            } catch (e: NumberFormatException) {
                rowErrors = true
                return@map row.copy(amountError = "Use a number like 2, 1.5 or 1 1/2") to null
            }
            if (amount != null && amount < 0) {
                rowErrors = true
                return@map row.copy(amountError = "Must be positive") to null
            }
            row to Ingredient(row.name, amount, row.unit)
        }
        val stepRows = s.steps.map { row ->
            val text = row.timerMinutes.trim().replace(',', '.')
            val minutes = if (text.isEmpty()) null else text.toDoubleOrNull()
            if (text.isNotEmpty() && (minutes == null || minutes < 0 || minutes > 24 * 60)) {
                rowErrors = true
                row.copy(timerError = "Minutes, e.g. 5 or 0.5") to null
            } else {
                row to Step(row.text, minutes?.let { (it * 60).roundToInt() }?.takeIf { it > 0 })
            }
        }
        val recipe = Recipe(
            id = original?.id ?: 0,
            title = s.title,
            description = s.description,
            photoUri = s.photoUri,
            servings = s.servings.toIntOrNull() ?: 0,
            prepMinutes = s.prepMinutes.toIntOrNull() ?: 0,
            cookMinutes = s.cookMinutes.toIntOrNull() ?: 0,
            tags = s.tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() },
            isFavorite = original?.isFavorite ?: false,
            ingredients = ingredientRows.mapNotNull { it.second }.filter { it.name.isNotBlank() },
            steps = stepRows.mapNotNull { it.second }.filter { it.text.isNotBlank() },
        )
        val errors = RecipeValidator.validate(recipe)
        if (!errors.isValid || rowErrors) {
            _state.update {
                it.copy(errors = errors, ingredients = ingredientRows.map { r -> r.first }, steps = stepRows.map { r -> r.first })
            }
            viewModelScope.launch { events.send(RecipeEditEvent.Message("Please fix the highlighted fields")) }
            return
        }
        _state.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val id = recipes.save(recipe)
            val old = original?.photoUri
            if (old != null && old != recipe.photoUri) files.deletePhoto(old)
            _state.update { it.copy(isSaving = false, isDirty = false) }
            events.send(RecipeEditEvent.Saved(id, isNew = original == null))
        }
    }

    private companion object {
        const val PENDING_PHOTO = "pending_photo"
    }
}
