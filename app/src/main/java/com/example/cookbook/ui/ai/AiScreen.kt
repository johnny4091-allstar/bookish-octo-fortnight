package com.example.cookbook.ui.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.util.AmountFormatter
import com.example.cookbook.ui.components.NumberStepper
import com.example.cookbook.ui.components.formatMinutes

private val dayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

@Composable
fun AiScreen(
    onOpenRecipe: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlanner: () -> Unit,
    viewModel: AiViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val hasKey by viewModel.hasApiKey.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                is AiEvent.Saved -> {
                    val result = snackbar.showSnackbar("Saved \"${event.title}\"", actionLabel = "View")
                    if (result == SnackbarResult.ActionPerformed) onOpenRecipe(event.id)
                }
                is AiEvent.Message -> snackbar.showSnackbar(event.text)
                AiEvent.PlanApplied -> {
                    val result = snackbar.showSnackbar("Meal plan added", actionLabel = "Open planner")
                    if (result == SnackbarResult.ActionPerformed) onOpenPlanner()
                }
            }
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("AI ideas") }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Recipe ideas") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Week plan") })
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!hasKey) MissingKeyCard(onOpenSettings)
                if (tab == 0) {
                    SuggestSection(state, viewModel, onPreview = { preview = it }, onOpenRecipe, onOpenSettings)
                } else {
                    PlanSection(state, viewModel, onOpenSettings)
                }
            }
        }
    }

    val suggestions = (state.suggestions as? AiResultState.Success)?.data
    preview?.let { index ->
        val recipe = suggestions?.getOrNull(index)
        if (recipe == null) {
            preview = null
        } else {
            RecipePreviewDialog(
                recipe = recipe,
                saved = index in state.savedIds,
                onDismiss = { preview = null },
                onSave = { viewModel.save(index) },
            )
        }
    }
}

@Composable
private fun MissingKeyCard(onOpenSettings: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Key, contentDescription = null)
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text("Add your API key", style = MaterialTheme.typography.titleSmall)
                Text("AI ideas need an Anthropic API key.", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onOpenSettings) { Text("Settings") }
        }
    }
}

@Composable
private fun SuggestSection(
    state: AiUiState,
    viewModel: AiViewModel,
    onPreview: (Int) -> Unit,
    onOpenRecipe: (Long) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val form = state.form
    val loading = state.suggestions is AiResultState.Loading
    OutlinedTextField(
        value = form.ingredients,
        onValueChange = { v -> viewModel.updateForm { it.copy(ingredients = v) } },
        label = { Text("Ingredients on hand") },
        placeholder = { Text("e.g. chicken, rice, spinach") },
        supportingText = { Text("Comma separated (optional)") },
        minLines = 2,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = form.preferences,
        onValueChange = { v -> viewModel.updateForm { it.copy(preferences = v) } },
        label = { Text("Dietary preferences") },
        placeholder = { Text("e.g. vegetarian, gluten-free") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = form.maxMinutes,
        onValueChange = { v -> viewModel.updateForm { it.copy(maxMinutes = v.filter(Char::isDigit).take(4), maxMinutesError = null) } },
        label = { Text("Time limit (minutes)") },
        isError = form.maxMinutesError != null,
        supportingText = { Text(form.maxMinutesError ?: "Optional") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Servings", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        NumberStepper(form.servings, { v -> viewModel.updateForm { it.copy(servings = v) } }, label = "servings", range = 1..20)
    }
    Button(onClick = viewModel::suggest, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.AutoAwesome, contentDescription = null)
        Text("Suggest 3 recipes", Modifier.padding(start = 8.dp))
    }

    when (val s = state.suggestions) {
        AiResultState.Idle -> Unit
        AiResultState.Loading -> LoadingRow("Asking for ideas… this can take up to a minute")
        is AiResultState.Error -> ErrorCard(s, onRetry = viewModel::suggest, onOpenSettings = onOpenSettings)
        is AiResultState.Success -> {
            HorizontalDivider()
            Text("Suggestions", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            s.data.forEachIndexed { index, recipe ->
                SuggestionCard(
                    recipe = recipe,
                    savedId = state.savedIds[index],
                    onPreview = { onPreview(index) },
                    onSave = { viewModel.save(index) },
                    onOpen = onOpenRecipe,
                )
            }
        }
    }
}

@Composable
private fun SuggestionCard(
    recipe: Recipe,
    savedId: Long?,
    onPreview: () -> Unit,
    onSave: () -> Unit,
    onOpen: (Long) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(recipe.title, style = MaterialTheme.typography.titleMedium)
            if (recipe.description.isNotBlank()) Text(recipe.description, style = MaterialTheme.typography.bodyMedium)
            Text(
                "${formatMinutes(recipe.totalMinutes)} · serves ${recipe.servings} · ${recipe.ingredients.size} ingredients",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onPreview) { Text("Preview") }
                if (savedId == null) {
                    Button(onClick = onSave) { Text("Save to cookbook") }
                } else {
                    OutlinedButton(onClick = { onOpen(savedId) }) {
                        Icon(Icons.Filled.Check, contentDescription = null)
                        Text("Saved · Open", Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanSection(state: AiUiState, viewModel: AiViewModel, onOpenSettings: () -> Unit) {
    val form = state.planForm
    Text(
        "Builds a week of breakfasts, lunches and dinners from your ${state.savedRecipeCount} saved recipes.",
        style = MaterialTheme.typography.bodyMedium,
    )
    OutlinedTextField(
        value = form.preferences,
        onValueChange = { v -> viewModel.updatePlanForm { it.copy(preferences = v) } },
        label = { Text("Preferences") },
        placeholder = { Text("e.g. light lunches, fish twice a week") },
        modifier = Modifier.fillMaxWidth(),
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Servings per meal", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        NumberStepper(form.servings, { v -> viewModel.updatePlanForm { it.copy(servings = v) } }, label = "servings", range = 1..20)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !form.nextWeek, onClick = { viewModel.updatePlanForm { it.copy(nextWeek = false) } }, label = { Text("This week") })
        FilterChip(selected = form.nextWeek, onClick = { viewModel.updatePlanForm { it.copy(nextWeek = true) } }, label = { Text("Next week") })
    }
    Button(
        onClick = viewModel::suggestPlan,
        enabled = state.plan !is AiResultState.Loading && state.savedRecipeCount > 0,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(Icons.Filled.AutoAwesome, contentDescription = null)
        Text("Suggest a meal plan for the week", Modifier.padding(start = 8.dp))
    }
    if (state.savedRecipeCount == 0) {
        Text("Save a few recipes first.", color = MaterialTheme.colorScheme.error)
    }
    when (val s = state.plan) {
        AiResultState.Idle -> Unit
        AiResultState.Loading -> LoadingRow("Planning your week…")
        is AiResultState.Error -> ErrorCard(s, onRetry = viewModel::suggestPlan, onOpenSettings = onOpenSettings)
        is AiResultState.Success -> {
            HorizontalDivider()
            Text("Proposed plan", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            s.data.groupBy { it.suggestion.dayIndex }.toSortedMap().forEach { (day, items) ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(dayNames[day], style = MaterialTheme.typography.titleSmall)
                        items.sortedBy { it.suggestion.slot.ordinal }.forEach { item ->
                            Text(
                                "${item.suggestion.slot.label}: ${item.recipeTitle} (×${item.suggestion.servings})",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = viewModel::applyPlan) { Text(if (form.nextWeek) "Add to next week" else "Add to this week") }
                TextButton(onClick = viewModel::clearPlan) { Text("Discard") }
            }
        }
    }
}

@Composable
private fun LoadingRow(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(Modifier.semantics { contentDescription = "Loading" })
        Text(text, Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ErrorCard(error: AiResultState.Error, onRetry: () -> Unit, onOpenSettings: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                Text(
                    error.message,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (error.needsSettings) {
                    Button(onClick = onOpenSettings) { Text("Open settings") }
                } else {
                    OutlinedButton(onClick = onRetry) { Text("Try again") }
                }
            }
        }
    }
}

@Composable
private fun RecipePreviewDialog(recipe: Recipe, saved: Boolean, onDismiss: () -> Unit, onSave: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(recipe.title) },
        text = {
            Box(Modifier.heightIn(max = 480.dp)) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (recipe.description.isNotBlank()) Text(recipe.description)
                    Text(
                        "Prep ${formatMinutes(recipe.prepMinutes)} · Cook ${formatMinutes(recipe.cookMinutes)} · Serves ${recipe.servings}",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text("Ingredients", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                    recipe.ingredients.forEach { Text("• " + AmountFormatter.formatIngredient(it.amount, it.unit, it.name)) }
                    Text("Steps", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                    recipe.steps.forEachIndexed { i, step -> Text("${i + 1}. ${step.text}") }
                }
            }
        },
        confirmButton = {
            if (saved) {
                TextButton(onClick = onDismiss) { Text("Saved") }
            } else {
                TextButton(onClick = {
                    onSave()
                    onDismiss()
                }) { Text("Save to cookbook") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
