package com.example.cookbook.ui.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.example.cookbook.domain.model.MealSlot
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val chipDate = DateTimeFormatter.ofPattern("EEE d", Locale.getDefault())

/** Lets the user choose a day and meal slot (used for "add to plan" and "move"). */
@Composable
fun DaySlotPickerDialog(
    title: String,
    days: List<LocalDate>,
    initialDate: LocalDate,
    initialSlot: MealSlot,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, MealSlot) -> Unit,
) {
    var date by remember { mutableStateOf(initialDate) }
    var slot by remember { mutableStateOf(initialSlot) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Day", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    days.forEach { d ->
                        FilterChip(selected = d == date, onClick = { date = d }, label = { Text(d.format(chipDate)) })
                    }
                }
                Text("Meal", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MealSlot.entries.forEach { s ->
                        FilterChip(selected = s == slot, onClick = { slot = s }, label = { Text(s.label) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(date, slot) }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
