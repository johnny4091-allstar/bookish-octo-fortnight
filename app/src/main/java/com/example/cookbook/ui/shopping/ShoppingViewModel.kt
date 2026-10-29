package com.example.cookbook.ui.shopping

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cookbook.domain.model.ShoppingItem
import com.example.cookbook.domain.repository.ShoppingRepository
import com.example.cookbook.domain.util.AmountFormatter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ShoppingUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val toBuy: List<ShoppingItem> = emptyList(),
    val completed: List<ShoppingItem> = emptyList(),
) {
    val isEmpty: Boolean get() = toBuy.isEmpty() && completed.isEmpty()

    fun asShareText(): String = toBuy.joinToString("\n") {
        "☐ " + AmountFormatter.formatIngredient(it.amount, it.unit, it.name)
    }
}

/** Result of validating the "add item" form; null fields mean valid. */
data class AddItemErrors(val name: String? = null, val amount: String? = null)

@HiltViewModel
class ShoppingViewModel @Inject constructor(
    private val repository: ShoppingRepository,
) : ViewModel() {

    val state: StateFlow<ShoppingUiState> = repository.observeItems()
        .map { items ->
            ShoppingUiState(
                isLoading = false,
                toBuy = items.filterNot { it.checked },
                completed = items.filter { it.checked },
            )
        }
        .catch { emit(ShoppingUiState(isLoading = false, error = it.message ?: "Couldn't load the list")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShoppingUiState())

    fun toggle(item: ShoppingItem) = viewModelScope.launch { repository.setChecked(item.id, !item.checked) }
    fun delete(item: ShoppingItem) = viewModelScope.launch { repository.delete(item.id) }
    fun clearCompleted() = viewModelScope.launch { repository.clearCompleted() }
    fun clearAll() = viewModelScope.launch { repository.clearAll() }

    /** Validates and adds an item; returns errors if the input is invalid. */
    fun addItem(name: String, amountText: String, unit: String): AddItemErrors? {
        val nameError = if (name.isBlank()) "Enter an item name" else null
        val amount = try {
            AmountFormatter.parse(amountText)
        } catch (e: NumberFormatException) {
            return AddItemErrors(name = nameError, amount = "Use a number like 2 or 1 1/2")
        }
        if (nameError != null) return AddItemErrors(name = nameError)
        if (amount != null && amount <= 0) return AddItemErrors(amount = "Must be more than 0")
        viewModelScope.launch { repository.addItem(name, amount, unit) }
        return null
    }
}
