package com.example.cookbook.ui.shopping

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.cookbook.domain.model.ShoppingItem
import com.example.cookbook.domain.util.AmountFormatter
import com.example.cookbook.ui.components.EmptyState
import com.example.cookbook.ui.components.ErrorState
import com.example.cookbook.ui.components.LoadingState
import kotlinx.coroutines.launch

@Composable
fun ShoppingScreen(viewModel: ShoppingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var confirmClearAll by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Shopping list") },
                actions = {
                    if (state.toBuy.isNotEmpty()) {
                        IconButton(onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Shopping list")
                                putExtra(Intent.EXTRA_TEXT, state.asShareText())
                            }
                            try {
                                context.startActivity(Intent.createChooser(send, "Share shopping list"))
                            } catch (_: ActivityNotFoundException) {
                                scope.launch { snackbar.showSnackbar("No app available to share with") }
                            }
                        }) { Icon(Icons.Filled.Share, contentDescription = "Share list") }
                    }
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More options") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Clear completed") },
                            enabled = state.completed.isNotEmpty(),
                            onClick = {
                                menuOpen = false
                                viewModel.clearCompleted()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Clear all") },
                            enabled = !state.isEmpty,
                            onClick = {
                                menuOpen = false
                                confirmClearAll = true
                            },
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Filled.Add, contentDescription = "Add item") }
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
                state.error != null -> ErrorState(state.error!!)
                state.isEmpty -> EmptyState(
                    title = "Your list is empty",
                    message = "Add ingredients from a recipe or your meal plan, or add items by hand.",
                    icon = Icons.Filled.ShoppingCart,
                    actionLabel = "Add item",
                    onAction = { showAdd = true },
                )
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                    item { SectionTitle("To buy (${state.toBuy.size})") }
                    items(state.toBuy, key = { it.id }) { item ->
                        ShoppingRow(item, onToggle = { viewModel.toggle(item) }, onDelete = { viewModel.delete(item) })
                    }
                    if (state.completed.isNotEmpty()) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SectionTitle("Completed (${state.completed.size})", Modifier.weight(1f))
                                TextButton(onClick = viewModel::clearCompleted, modifier = Modifier.padding(end = 8.dp)) {
                                    Text("Clear")
                                }
                            }
                        }
                        items(state.completed, key = { it.id }) { item ->
                            ShoppingRow(item, onToggle = { viewModel.toggle(item) }, onDelete = { viewModel.delete(item) })
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddItemDialog(onDismiss = { showAdd = false }, onAdd = viewModel::addItem)
    }
    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Clear the whole list?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearAll = false
                    viewModel.clearAll()
                }) { Text("Clear all") }
            },
            dismissButton = { TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics { heading() },
    )
}

@Composable
private fun ShoppingRow(item: ShoppingItem, onToggle: () -> Unit, onDelete: () -> Unit) {
    val label = AmountFormatter.formatIngredient(item.amount, item.unit, item.name)
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = item.checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = item.checked, onCheckedChange = null, modifier = Modifier.padding(12.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            textDecoration = if (item.checked) TextDecoration.LineThrough else null,
            color = if (item.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDelete) { Icon(Icons.Filled.Close, contentDescription = "Remove $label") }
    }
}

@Composable
private fun AddItemDialog(onDismiss: () -> Unit, onAdd: (String, String, String) -> AddItemErrors?) {
    var name by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var unit by rememberSaveable { mutableStateOf("") }
    var errors by remember { mutableStateOf(AddItemErrors()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errors = errors.copy(name = null)
                    },
                    label = { Text("Item *") },
                    isError = errors.name != null,
                    supportingText = errors.name?.let { { Text(it) } },
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amount,
                        onValueChange = {
                            amount = it
                            errors = errors.copy(amount = null)
                        },
                        label = { Text("Qty") },
                        isError = errors.amount != null,
                        supportingText = errors.amount?.let { { Text(it) } },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Unit") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val result = onAdd(name, amount, unit)
                if (result == null) onDismiss() else errors = result
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
