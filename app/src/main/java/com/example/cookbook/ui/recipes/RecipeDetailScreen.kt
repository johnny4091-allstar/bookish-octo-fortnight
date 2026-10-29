package com.example.cookbook.ui.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.cookbook.domain.model.MealSlot
import com.example.cookbook.domain.util.AmountFormatter
import com.example.cookbook.ui.components.EmptyState
import com.example.cookbook.ui.components.InfoChip
import com.example.cookbook.ui.components.ErrorState
import com.example.cookbook.ui.components.LoadingState
import com.example.cookbook.ui.components.NumberStepper
import com.example.cookbook.ui.components.RecipeImage
import com.example.cookbook.ui.components.formatMinutes
import com.example.cookbook.ui.components.formatTimer
import com.example.cookbook.ui.planner.DaySlotPickerDialog
import java.time.LocalDate

@Composable
fun RecipeDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onStartCooking: (id: Long, servings: Int) -> Unit,
    viewModel: RecipeDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var planDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                is RecipeDetailEvent.Message -> snackbar.showSnackbar(event.text)
                RecipeDetailEvent.Deleted -> onBack()
            }
        }
    }

    val loaded = state as? RecipeDetailUiState.Loaded
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(loaded?.recipe?.title ?: "Recipe", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (loaded != null) {
                        val fav = loaded.recipe.isFavorite
                        IconButton(onClick = viewModel::toggleFavorite) {
                            Icon(
                                if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = if (fav) "Remove from favorites" else "Add to favorites",
                            )
                        }
                        IconButton(onClick = { onEdit(loaded.recipe.id) }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit recipe")
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete recipe")
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            when (val s = state) {
                RecipeDetailUiState.Loading -> LoadingState()
                RecipeDetailUiState.NotFound -> EmptyState(
                    title = "Recipe not found",
                    message = "It may have been deleted.",
                    actionLabel = "Go back",
                    onAction = onBack,
                )
                is RecipeDetailUiState.Error -> ErrorState(s.message)
                is RecipeDetailUiState.Loaded -> RecipeDetailContent(
                    state = s,
                    onServingsChange = viewModel::setServings,
                    onStartCooking = { onStartCooking(s.recipe.id, s.servings) },
                    onAddToShopping = viewModel::addToShoppingList,
                    onAddToPlan = { planDialog = true },
                )
            }
        }
    }

    if (confirmDelete && loaded != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete recipe?") },
            text = { Text("\"${loaded.recipe.title}\" will be removed, along with any meal plan entries that use it.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    if (planDialog) {
        val today = LocalDate.now()
        DaySlotPickerDialog(
            title = "Add to meal plan",
            days = (0L until 14L).map { today.plusDays(it) },
            initialDate = today,
            initialSlot = MealSlot.DINNER,
            confirmLabel = "Add",
            onDismiss = { planDialog = false },
            onConfirm = { date, slot ->
                planDialog = false
                viewModel.addToMealPlan(date, slot)
            },
        )
    }
}

@Composable
private fun RecipeDetailContent(
    state: RecipeDetailUiState.Loaded,
    onServingsChange: (Int) -> Unit,
    onStartCooking: () -> Unit,
    onAddToShopping: () -> Unit,
    onAddToPlan: () -> Unit,
) {
    val recipe = state.recipe
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        RecipeImage(
            recipe.photoUri,
            contentDescription = "Photo of ${recipe.title}",
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
            shape = MaterialTheme.shapes.extraSmall,
        )
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(recipe.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            if (recipe.description.isNotBlank()) {
                Text(recipe.description, style = MaterialTheme.typography.bodyLarge)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InfoChip("Prep ${formatMinutes(recipe.prepMinutes)}")
                InfoChip("Cook ${formatMinutes(recipe.cookMinutes)}")
                recipe.tags.forEach { InfoChip(it) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Servings", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                NumberStepper(state.servings, onServingsChange, label = "servings")
            }
            if (state.servings != recipe.servings) {
                Text(
                    "Amounts scaled from ${recipe.servings} servings",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Button(onClick = onStartCooking, modifier = Modifier.fillMaxWidth(), enabled = recipe.steps.isNotEmpty()) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Text("Start cooking", modifier = Modifier.padding(start = 8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onAddToShopping, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.AddShoppingCart, contentDescription = null)
                    Text("Shopping list", modifier = Modifier.padding(start = 8.dp))
                }
                OutlinedButton(onClick = onAddToPlan, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                    Text("Meal plan", modifier = Modifier.padding(start = 8.dp))
                }
            }
            HorizontalDivider()
            Text("Ingredients", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            state.scaledIngredients.forEach { ing ->
                Row(verticalAlignment = Alignment.Top) {
                    Text("•", modifier = Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        AmountFormatter.formatIngredient(ing.amount, ing.unit, ing.name),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            HorizontalDivider()
            Text("Steps", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            recipe.steps.forEachIndexed { index, step ->
                Row(verticalAlignment = Alignment.Top) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                "${index + 1}",
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    Column(
                        Modifier
                            .padding(start = 12.dp)
                            .widthIn(max = 640.dp),
                    ) {
                        Text(step.text, style = MaterialTheme.typography.bodyLarge)
                        step.timerSeconds?.let {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                                Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(
                                    "Timer ${formatTimer(it.toLong())}",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
