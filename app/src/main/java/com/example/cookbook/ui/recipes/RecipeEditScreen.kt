package com.example.cookbook.ui.recipes

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.cookbook.ui.components.EmptyState
import com.example.cookbook.ui.components.LoadingState
import com.example.cookbook.ui.components.RecipeImage

@Composable
fun RecipeEditScreen(
    onBack: () -> Unit,
    onSaved: (id: Long, isNew: Boolean) -> Unit,
    viewModel: RecipeEditViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.onPhotoPicked(uri)
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        viewModel.onCameraResult(ok)
    }

    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                is RecipeEditEvent.Saved -> onSaved(event.id, event.isNew)
                is RecipeEditEvent.Message -> snackbar.showSnackbar(event.text)
            }
        }
    }

    val requestClose = {
        if (state.isDirty) {
            confirmDiscard = true
        } else {
            viewModel.discard()
            onBack()
        }
    }
    BackHandler(onBack = requestClose)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.isNew) "New recipe" else "Edit recipe") },
                navigationIcon = {
                    IconButton(onClick = requestClose) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                },
                actions = {
                    TextButton(onClick = viewModel::save, enabled = !state.isSaving && !state.isLoading) { Text("Save") }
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
            when {
                state.isLoading -> LoadingState()
                state.loadError != null -> EmptyState(
                    title = state.loadError!!,
                    message = "It may have been deleted.",
                    actionLabel = "Go back",
                    onAction = onBack,
                )
                else -> RecipeForm(
                    state = state,
                    viewModel = viewModel,
                    onPickPhoto = {
                        pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onTakePhoto = { takePhoto.launch(viewModel.prepareCameraPhoto()) },
                )
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("Your unsaved changes will be lost.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    viewModel.discard()
                    onBack()
                }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } },
        )
    }
}

@Composable
private fun RecipeForm(
    state: RecipeFormState,
    viewModel: RecipeEditViewModel,
    onPickPhoto: () -> Unit,
    onTakePhoto: () -> Unit,
) {
    val errors = state.errors
    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RecipeImage(
            state.photoUri,
            contentDescription = if (state.photoUri != null) "Recipe photo" else null,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onPickPhoto) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                Text("Gallery", Modifier.padding(start = 8.dp))
            }
            OutlinedButton(onClick = onTakePhoto) {
                Icon(Icons.Filled.PhotoCamera, contentDescription = null)
                Text("Camera", Modifier.padding(start = 8.dp))
            }
            if (state.photoUri != null) {
                TextButton(onClick = viewModel::removePhoto) { Text("Remove photo") }
            }
        }
        OutlinedTextField(
            value = state.title,
            onValueChange = viewModel::onTitle,
            label = { Text("Title *") },
            isError = errors.title != null,
            supportingText = errors.title?.let { { Text(it) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.description,
            onValueChange = viewModel::onDescription,
            label = { Text("Description") },
            minLines = 2,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(state.servings, viewModel::onServings, "Servings *", errors.servings, Modifier.weight(1f))
            NumberField(state.prepMinutes, viewModel::onPrep, "Prep (min)", errors.prep, Modifier.weight(1f))
            NumberField(state.cookMinutes, viewModel::onCook, "Cook (min)", errors.cook, Modifier.weight(1f))
        }
        OutlinedTextField(
            value = state.tags,
            onValueChange = viewModel::onTags,
            label = { Text("Tags / categories") },
            supportingText = { Text("Comma separated, e.g. Dinner, Vegetarian") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        HorizontalDivider()
        Text("Ingredients", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        errors.ingredients?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.ingredients.forEachIndexed { index, row ->
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = row.amount,
                    onValueChange = { viewModel.onIngredientChange(row.copy(amount = it)) },
                    label = { Text("Qty") },
                    isError = row.amountError != null,
                    supportingText = row.amountError?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.weight(0.9f),
                )
                OutlinedTextField(
                    value = row.unit,
                    onValueChange = { viewModel.onIngredientChange(row.copy(unit = it)) },
                    label = { Text("Unit") },
                    singleLine = true,
                    modifier = Modifier.weight(0.9f),
                )
                OutlinedTextField(
                    value = row.name,
                    onValueChange = { viewModel.onIngredientChange(row.copy(name = it)) },
                    label = { Text("Ingredient") },
                    singleLine = true,
                    modifier = Modifier.weight(1.8f),
                )
                IconButton(onClick = { viewModel.removeIngredient(row.key) }, modifier = Modifier.padding(top = 4.dp)) {
                    Icon(Icons.Filled.Delete, contentDescription = "Remove ingredient ${index + 1}")
                }
            }
        }
        OutlinedButton(onClick = viewModel::addIngredient) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text("Add ingredient", Modifier.padding(start = 8.dp))
        }

        HorizontalDivider()
        Text("Steps", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        errors.steps?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.steps.forEachIndexed { index, row ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Step ${index + 1}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = { viewModel.moveStep(row.key, -1) }, enabled = index > 0) {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = "Move step ${index + 1} up")
                        }
                        IconButton(onClick = { viewModel.moveStep(row.key, 1) }, enabled = index < state.steps.lastIndex) {
                            Icon(Icons.Filled.ArrowDownward, contentDescription = "Move step ${index + 1} down")
                        }
                        IconButton(onClick = { viewModel.removeStep(row.key) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove step ${index + 1}")
                        }
                    }
                    OutlinedTextField(
                        value = row.text,
                        onValueChange = { viewModel.onStepChange(row.copy(text = it)) },
                        label = { Text("Instructions") },
                        minLines = 2,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = row.timerMinutes,
                        onValueChange = { viewModel.onStepChange(row.copy(timerMinutes = it)) },
                        label = { Text("Timer (minutes, optional)") },
                        isError = row.timerError != null,
                        supportingText = row.timerError?.let { { Text(it) } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        OutlinedButton(onClick = viewModel::addStep) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text("Add step", Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun NumberField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    error: String?,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        modifier = modifier,
    )
}
