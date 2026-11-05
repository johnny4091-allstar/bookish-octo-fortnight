package com.example.paintracker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.paintracker.domain.DAY_RATINGS
import com.example.paintracker.domain.Reflection
import com.example.paintracker.ui.components.ChipGroup
import com.example.paintracker.ui.components.LocalDatePickerDialog
import com.example.paintracker.ui.components.PainCard
import com.example.paintracker.ui.components.SectionLabel
import com.example.paintracker.ui.theme.Accent
import com.example.paintracker.ui.theme.AccentForeground
import com.example.paintracker.ui.theme.Border
import com.example.paintracker.ui.theme.MutedForeground
import com.example.paintracker.ui.theme.Primary
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val REFLECTION_DATE = DateTimeFormatter.ofPattern("EEE, MMM d")
private val FIELD_DATE = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy")

@Composable
fun ReflectScreen(
    reflections: List<Reflection>,
    onSave: (date: String, rating: String, functionLevel: Int, notes: String) -> Unit,
    onDelete: (String) -> Unit,
) {
    var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var rating by rememberSaveable { mutableStateOf("Okay") }
    var functionLevel by rememberSaveable { mutableIntStateOf(5) }
    var notes by rememberSaveable { mutableStateOf("") }
    var pickDate by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "form") {
            PainCard {
                Text("Daily reflection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "A quick end-of-day check-in on how you coped, separate from individual episodes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedForeground,
                )

                Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column {
                        SectionLabel("Date")
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            onClick = { pickDate = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    LocalDate.parse(date).format(FIELD_DATE),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(Icons.Outlined.CalendarMonth, contentDescription = "Change date", tint = MutedForeground)
                            }
                        }
                    }
                    Column {
                        SectionLabel("How was your day overall?")
                        Spacer(Modifier.height(10.dp))
                        ChipGroup(DAY_RATINGS, { it == rating }, { rating = it })
                    }
                    Column {
                        SectionLabel("Ability to function today: $functionLevel/10")
                        SeveritySlider(functionLevel) { functionLevel = it }
                    }
                    Column {
                        SectionLabel("Notes")
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            placeholder = { Text("What helped, what set you back, how you felt") },
                            minLines = 4,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Button(
                        onClick = {
                            onSave(date, rating, functionLevel, notes)
                            notes = ""
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Primary),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text("Save reflection", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        items(reflections, key = { it.id }) { r ->
            PainCard(padding = 16) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        LocalDate.parse(r.date).format(REFLECTION_DATE),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(shape = CircleShape, color = Accent) {
                        Text(
                            r.rating,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = AccentForeground,
                        )
                    }
                }
                Text(
                    "Function level ${r.functionLevel}/10",
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedForeground,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (r.notes.isNotBlank()) {
                    Text(
                        r.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedForeground,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                DeleteButton { onDelete(r.id) }
            }
        }
    }

    if (pickDate) {
        LocalDatePickerDialog(
            initial = LocalDate.parse(date),
            onDismiss = { pickDate = false },
            onPick = {
                date = it.toString()
                pickDate = false
            },
        )
    }
}
