package com.example.cookbook.ui.planner

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.cookbook.domain.model.MealSlot
import com.example.cookbook.domain.model.PlannedMeal
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.util.Dates
import com.example.cookbook.ui.components.ErrorState
import com.example.cookbook.ui.components.LoadingState
import com.example.cookbook.ui.components.NumberStepper
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFormat = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.getDefault())
private val rangeFormat = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

private data class SlotTarget(val date: LocalDate, val slot: MealSlot)

@Composable
fun PlannerScreen(onOpenRecipe: (Long) -> Unit, viewModel: PlannerViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var addTarget by remember { mutableStateOf<SlotTarget?>(null) }
    var selectedMeal by remember { mutableStateOf<PlannedMeal?>(null) }
    var moveMeal by remember { mutableStateOf<PlannedMeal?>(null) }

    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Meal planner") },
                actions = {
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More options") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Add week to shopping list") }, onClick = {
                            menuOpen = false
                            viewModel.addWeekToShoppingList()
                        })
                        DropdownMenuItem(text = { Text("Copy week to next week") }, enabled = !state.weekIsEmpty, onClick = {
                            menuOpen = false
                            viewModel.copyWeekForward()
                        })
                        DropdownMenuItem(text = { Text("Go to this week") }, onClick = {
                            menuOpen = false
                            viewModel.thisWeek()
                        })
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            WeekHeader(state.weekStart, onPrevious = viewModel::previousWeek, onNext = viewModel::nextWeek)
            Box(Modifier.weight(1f)) {
                when {
                    state.isLoading -> LoadingState()
                    state.error != null -> ErrorState(state.error!!)
                    else -> LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(state.days, key = { it.date.toEpochDay() }) { day ->
                            DayCard(
                                day = day,
                                onAdd = { slot -> addTarget = SlotTarget(day.date, slot) },
                                onMealClick = { selectedMeal = it },
                                onCopyForward = { viewModel.copyDayForward(day.date) },
                            )
                        }
                    }
                }
            }
        }
    }

    addTarget?.let { target ->
        RecipePickerDialog(
            title = "${target.slot.label} · ${target.date.format(dayFormat)}",
            recipes = state.recipes,
            onDismiss = { addTarget = null },
            onPick = { recipe ->
                addTarget = null
                viewModel.assign(target.date, target.slot, recipe)
            },
        )
    }
    selectedMeal?.let { meal ->
        MealActionsDialog(
            meal = meal,
            onDismiss = { selectedMeal = null },
            onOpen = {
                selectedMeal = null
                onOpenRecipe(meal.entry.recipeId)
            },
            onServings = { viewModel.setServings(meal, it) },
            onMove = {
                selectedMeal = null
                moveMeal = meal
            },
            onRemove = {
                selectedMeal = null
                viewModel.remove(meal)
            },
        )
    }
    moveMeal?.let { meal ->
        DaySlotPickerDialog(
            title = "Move ${meal.recipeTitle}",
            days = Dates.weekDays(state.weekStart),
            initialDate = meal.entry.date,
            initialSlot = meal.entry.slot,
            confirmLabel = "Move",
            onDismiss = { moveMeal = null },
            onConfirm = { date, slot ->
                moveMeal = null
                viewModel.move(meal, date, slot)
            },
        )
    }
}

@Composable
private fun WeekHeader(weekStart: LocalDate, onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPrevious) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous week")
        }
        Text(
            "${weekStart.format(rangeFormat)} – ${weekStart.plusDays(6).format(rangeFormat)}",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
        )
        IconButton(onClick = onNext) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next week")
        }
    }
}

@Composable
private fun DayCard(
    day: DayPlan,
    onAdd: (MealSlot) -> Unit,
    onMealClick: (PlannedMeal) -> Unit,
    onCopyForward: () -> Unit,
) {
    val isToday = day.date == LocalDate.now()
    Card(
        colors = if (isToday) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer) else CardDefaults.cardColors(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    day.date.format(dayFormat) + if (isToday) " · Today" else "",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                )
                IconButton(onClick = onCopyForward, enabled = !day.isEmpty) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy ${day.date.format(dayFormat)} to the next day")
                }
            }
            MealSlot.entries.forEach { slot ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(
                        slot.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(80.dp),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        day.meals[slot].orEmpty().forEach { meal ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable(role = Role.Button, onClickLabel = "Meal options") { onMealClick(meal) },
                            ) {
                                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        meal.recipeTitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        "×${meal.entry.servings}",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(start = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                    IconButton(onClick = { onAdd(slot) }) {
                        Icon(Icons.Filled.Add, contentDescription = "Add ${slot.label.lowercase()} on ${day.date.format(dayFormat)}")
                    }
                }
            }
        }
    }
}

@Composable
private fun RecipePickerDialog(
    title: String,
    recipes: List<Recipe>,
    onDismiss: () -> Unit,
    onPick: (Recipe) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = recipes.filter {
        query.isBlank() || it.title.contains(query, ignoreCase = true) || it.tags.any { t -> t.contains(query, ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search recipes") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (recipes.isEmpty()) {
                    Text("You don't have any recipes yet.", modifier = Modifier.padding(top = 16.dp))
                } else if (filtered.isEmpty()) {
                    Text("No matching recipes.", modifier = Modifier.padding(top = 16.dp))
                }
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(filtered, key = { it.id }) { recipe ->
                        ListItem(
                            headlineContent = { Text(recipe.title) },
                            supportingContent = { Text("Serves ${recipe.servings}") },
                            modifier = Modifier.clickable(role = Role.Button) { onPick(recipe) },
                        )
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun MealActionsDialog(
    meal: PlannedMeal,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onServings: (Int) -> Unit,
    onMove: () -> Unit,
    onRemove: () -> Unit,
) {
    var servings by remember(meal.entry.id) { mutableStateOf(meal.entry.servings) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(meal.recipeTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${meal.entry.slot.label} · ${meal.entry.date.format(dayFormat)}")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Servings", modifier = Modifier.weight(1f))
                    NumberStepper(servings, {
                        servings = it
                        onServings(it)
                    }, label = "servings")
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onOpen) { Text("Open recipe") }
                    TextButton(onClick = onMove) { Text("Move") }
                    TextButton(onClick = onRemove) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
