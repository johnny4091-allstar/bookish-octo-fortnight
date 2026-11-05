package com.example.paintracker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.paintracker.domain.DURATIONS
import com.example.paintracker.domain.HistoryFilters
import com.example.paintracker.domain.PainRecord
import com.example.paintracker.domain.applyFilters
import com.example.paintracker.domain.recordSummary
import com.example.paintracker.domain.severityLabel
import com.example.paintracker.domain.toggled
import com.example.paintracker.ui.components.ChipGroup
import com.example.paintracker.ui.components.EmptyState
import com.example.paintracker.ui.components.PainCard
import com.example.paintracker.ui.components.SectionLabel
import com.example.paintracker.ui.components.Tag
import com.example.paintracker.ui.theme.Border
import com.example.paintracker.ui.theme.Muted
import com.example.paintracker.ui.theme.MutedForeground
import com.example.paintracker.ui.theme.Primary
import com.example.paintracker.ui.theme.severityColor
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

private val CARD_DATE = DateTimeFormatter.ofPattern("EEE, MMM d")
private val CARD_TIME = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

@Composable
fun HistoryScreen(
    records: List<PainRecord>,
    filters: HistoryFilters,
    onFilters: (HistoryFilters) -> Unit,
    onDelete: (String) -> Unit,
) {
    if (records.isEmpty()) {
        Box(Modifier.padding(16.dp)) {
            EmptyState(
                "No records yet",
                "Use the Record tab to log your first pain episode. Everything stays on this device.",
            )
        }
        return
    }

    val visible = remember(records, filters) { applyFilters(records, filters) }
    var open by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "filters") {
            FilterPanel(records, visible.size, filters, onFilters, open) { open = !open }
        }
        if (visible.isEmpty()) {
            item(key = "none") {
                EmptyState("No matches", "No records match these filters.")
            }
        }
        items(visible, key = { it.id }) { r ->
            RecordCard(r, onDelete = { onDelete(r.id) })
        }
    }
}

@Composable
private fun FilterPanel(
    records: List<PainRecord>,
    visibleCount: Int,
    filters: HistoryFilters,
    onFilters: (HistoryFilters) -> Unit,
    open: Boolean,
    onToggleOpen: () -> Unit,
) {
    val locationOptions = remember(records) { records.flatMap { it.locations }.distinct().sorted() }
    val causeOptions = remember(records) { records.flatMap { it.aggravating }.distinct().sorted() }
    val interventionOptions = remember(records) {
        records.flatMap { it.alleviating + it.medications }.distinct().sorted()
    }

    PainCard(padding = 16) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = filters.search,
                onValueChange = { onFilters(filters.copy(search = it)) },
                placeholder = { Text("Search notes, symptoms, medications") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onToggleOpen,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (open) Primary else Border),
            ) {
                Text("Filters", color = if (open) Primary else MaterialTheme.colorScheme.onSurface)
            }
        }

        if (open) {
            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column {
                    SectionLabel("Severity ${filters.minSeverity}–${filters.maxSeverity}")
                    RangeSlider(
                        value = filters.minSeverity.toFloat()..filters.maxSeverity.toFloat(),
                        onValueChange = { range ->
                            onFilters(
                                filters.copy(
                                    minSeverity = range.start.roundToInt(),
                                    maxSeverity = range.endInclusive.roundToInt(),
                                ),
                            )
                        },
                        valueRange = 0f..10f,
                        steps = 9,
                        colors = SliderDefaults.colors(
                            thumbColor = Primary,
                            activeTrackColor = Primary,
                            inactiveTrackColor = Muted,
                            activeTickColor = Color.Transparent,
                            inactiveTickColor = Color.Transparent,
                        ),
                    )
                }
                FilterRow("Location", locationOptions, filters.locations) {
                    onFilters(filters.copy(locations = filters.locations.toggled(it)))
                }
                FilterRow("Cause", causeOptions, filters.aggravating) {
                    onFilters(filters.copy(aggravating = filters.aggravating.toggled(it)))
                }
                FilterRow("Intervention", interventionOptions, filters.interventions) {
                    onFilters(filters.copy(interventions = filters.interventions.toggled(it)))
                }
                FilterRow("Duration", DURATIONS, filters.durations) {
                    onFilters(filters.copy(durations = filters.durations.toggled(it)))
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$visibleCount of ${records.size} records",
                style = MaterialTheme.typography.labelMedium,
                color = MutedForeground,
                modifier = Modifier.weight(1f),
            )
            if (filters.isActive) {
                TextButton(onClick = { onFilters(HistoryFilters()) }) {
                    Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(14.dp), tint = Primary)
                    Spacer(Modifier.width(4.dp))
                    Text("Clear all", color = Primary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun FilterRow(title: String, options: List<String>, selected: List<String>, onToggle: (String) -> Unit) {
    if (options.isEmpty()) return
    Column {
        SectionLabel(title)
        Spacer(Modifier.height(8.dp))
        ChipGroup(options, { it in selected }, onToggle, small = true)
    }
}

@Composable
private fun RecordCard(record: PainRecord, onDelete: () -> Unit) {
    val time = Instant.ofEpochMilli(record.occurredAt).atZone(ZoneId.systemDefault())
    val summary = recordSummary(record)
    val tags = record.symptoms + record.aggravating + record.alleviating + record.medications

    PainCard(padding = 16) {
        Row(verticalAlignment = Alignment.Top) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = severityColor(record.severity),
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("${record.severity}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    record.locations.joinToString(", ").ifEmpty { "Pain record" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${time.format(CARD_DATE)} · ${time.format(CARD_TIME)} · " +
                        "${severityLabel(record.severity)} · ${record.duration}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedForeground,
                )
            }
        }
        if (summary.isNotEmpty()) {
            Text(
                summary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = Primary,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        if (tags.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tags.forEach { Tag(it) }
            }
        }
        if (record.notes.isNotBlank()) {
            Text(
                record.notes,
                style = MaterialTheme.typography.bodyMedium,
                color = MutedForeground,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        DeleteButton(onDelete)
    }
}

@Composable
fun DeleteButton(onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)) {
        Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = MutedForeground)
        Spacer(Modifier.width(6.dp))
        Text("Delete", style = MaterialTheme.typography.labelMedium, color = MutedForeground)
    }
}
