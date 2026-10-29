package com.example.cookbook.ui.recipes

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cookbook.data.io.FileStore
import com.example.cookbook.data.io.ImportException
import com.example.cookbook.data.io.RecipeJsonCodec
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.repository.RecipeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

data class RecipeListUiState(
    val query: String = "",
    val selectedTag: String? = null,
    val favoritesOnly: Boolean = false,
    val allTags: List<String> = emptyList(),
    val recipes: List<Recipe> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
) {
    val hasFilters: Boolean get() = query.isNotBlank() || selectedTag != null || favoritesOnly
}

sealed interface RecipeListEvent {
    data class Message(val text: String) : RecipeListEvent
    data class Share(val uri: Uri) : RecipeListEvent
}

private data class Filters(val query: String = "", val tag: String? = null, val favoritesOnly: Boolean = false)

@HiltViewModel
class RecipeListViewModel @Inject constructor(
    private val repository: RecipeRepository,
    private val files: FileStore,
) : ViewModel() {

    private val filters = MutableStateFlow(Filters())
    private val events = Channel<RecipeListEvent>(Channel.BUFFERED)
    val eventFlow: Flow<RecipeListEvent> = events.receiveAsFlow()

    private val searchResults = filters
        .map { it.query.trim() }
        .debounce(200)
        .flatMapLatest { repository.observeRecipes(it) }

    private val allTags = repository.observeRecipes("")
        .map { list -> list.flatMap { it.tags }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() } }

    val uiState: StateFlow<RecipeListUiState> =
        combine(filters, searchResults, allTags) { f, results, tags ->
            val filtered = results.filter { r ->
                (!f.favoritesOnly || r.isFavorite) &&
                    (f.tag == null || r.tags.any { it.equals(f.tag, ignoreCase = true) })
            }
            RecipeListUiState(
                query = f.query,
                selectedTag = f.tag,
                favoritesOnly = f.favoritesOnly,
                allTags = tags,
                recipes = filtered,
                isLoading = false,
            )
        }
            .catch { emit(RecipeListUiState(isLoading = false, error = it.message ?: "Couldn't load recipes")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecipeListUiState())

    // The text field must update immediately; uiState lags by the debounce.
    val query: StateFlow<String> = filters.map { it.query }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    fun onQueryChange(q: String) = filters.update { it.copy(query = q) }
    fun onTagSelected(tag: String?) = filters.update { it.copy(tag = if (it.tag == tag) null else tag) }
    fun onFavoritesToggled() = filters.update { it.copy(favoritesOnly = !it.favoritesOnly) }
    fun clearFilters() = filters.update { Filters() }

    fun toggleFavorite(recipe: Recipe) {
        viewModelScope.launch { repository.setFavorite(recipe.id, !recipe.isFavorite) }
    }

    fun exportToShare() = viewModelScope.launch {
        try {
            val all = repository.getAll()
            if (all.isEmpty()) return@launch events.send(RecipeListEvent.Message("No recipes to export"))
            val uri = files.shareableFile("cookbook-recipes.json", RecipeJsonCodec.export(all))
            events.send(RecipeListEvent.Share(uri))
        } catch (e: IOException) {
            events.send(RecipeListEvent.Message("Export failed: ${e.message}"))
        }
    }

    fun exportToFile(uri: Uri) = viewModelScope.launch {
        try {
            val all = repository.getAll()
            files.writeText(uri, RecipeJsonCodec.export(all))
            events.send(RecipeListEvent.Message("Exported ${all.size} recipes"))
        } catch (e: IOException) {
            events.send(RecipeListEvent.Message("Export failed: ${e.message}"))
        } catch (e: SecurityException) {
            events.send(RecipeListEvent.Message("Export failed: no permission to write that file"))
        }
    }

    fun importFromFile(uri: Uri) = viewModelScope.launch {
        try {
            val recipes = RecipeJsonCodec.import(files.readText(uri))
            recipes.forEach { repository.save(it) }
            events.send(RecipeListEvent.Message("Imported ${recipes.size} recipe${if (recipes.size == 1) "" else "s"}"))
        } catch (e: ImportException) {
            events.send(RecipeListEvent.Message(e.message ?: "Import failed"))
        } catch (e: IOException) {
            events.send(RecipeListEvent.Message("Couldn't read the file: ${e.message}"))
        } catch (e: SecurityException) {
            events.send(RecipeListEvent.Message("Couldn't read the file: permission denied"))
        }
    }
}
