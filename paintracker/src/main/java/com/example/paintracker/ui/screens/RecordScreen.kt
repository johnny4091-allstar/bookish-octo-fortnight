package com.example.paintracker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.paintracker.domain.AGGRAVATING
import com.example.paintracker.domain.ALLEVIATING
import com.example.paintracker.domain.DURATIONS
import com.example.paintracker.domain.LOCATIONS
import com.example.paintracker.domain.MEDICATIONS
import com.example.paintracker.domain.RECORD_STEPS
import com.example.paintracker.domain.RELIEF_DURATIONS
import com.example.paintracker.domain.RecordDraft
import com.example.paintracker.domain.SYMPTOMS
import com.example.paintracker.domain.severityLabel
import com.example.paintracker.domain.toggled
import com.example.paintracker.ui.components.ChipGroup
import com.example.paintracker.ui.components.LocalDatePickerDialog
import com.example.paintracker.ui.components.MultiPicker
import com.example.paintracker.ui.components.PainCard
import com.example.paintracker.ui.components.SectionLabel
import com.example.paintracker.ui.theme.Accent
import com.example.paintracker.ui.theme.AccentForeground
import com.example.paintracker.ui.theme.Border
import com.example.paintracker.ui.theme.Muted
import com.example.paintracker.ui.theme.MutedForeground
import com.example.paintracker.ui.theme.Primary
import com.example.paintracker.ui.theme.severityColor
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

@Composable
fun RecordScreen(
    draft: RecordDraft,
    showWelcome: Boolean,
    onChange: ((RecordDraft) -> RecordDraft) -> Unit,
    onSave: () -> Unit,
) {
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (showWelcome) {
            Surface(shape = RoundedCornerShape(20.dp), color = Accent, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Welcome", fontWeight = FontWeight.SemiBold, color = AccentForeground)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Record a pain episode in a few short steps — severity, where it hurts, what " +
                            "triggered it and what helped. After a few records your reports show what works.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AccentForeground,
                    )
                }
            }
        }

        PainCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Step ${draft.step + 1} of ${RECORD_STEPS.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = Primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(RECORD_STEPS[draft.step], style = MaterialTheme.typography.bodySmall, color = MutedForeground)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                RECORD_STEPS.indices.forEach { i ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (i <= draft.step) Primary else Muted),
                    )
                }
            }

            Column(
                Modifier
                    .padding(top = 20.dp)
                    .heightIn(min = 256.dp),
            ) {
                when (draft.step) {
                    0 -> SeverityStep(draft, onChange)
                    1 -> MultiPicker("Where did it hurt?", LOCATIONS, draft.locations) { v ->
                        onChange { it.copy(locations = it.locations.toggled(v)) }
                    }
                    2 -> MultiPicker("What did it feel like?", SYMPTOMS, draft.symptoms) { v ->
                        onChange { it.copy(symptoms = it.symptoms.toggled(v)) }
                    }
                    3 -> MultiPicker("What made it worse?", AGGRAVATING, draft.aggravating) { v ->
                        onChange { it.copy(aggravating = it.aggravating.toggled(v)) }
                    }
                    4 -> Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        MultiPicker("What made it better?", ALLEVIATING, draft.alleviating) { v ->
                            onChange { it.copy(alleviating = it.alleviating.toggled(v)) }
                        }
                        MultiPicker("Medications taken", MEDICATIONS, draft.medications) { v ->
                            onChange { it.copy(medications = it.medications.toggled(v)) }
                        }
                    }
                    5 -> ReliefStep(draft, onChange)
                    else -> NotesStep(draft, onChange)
                }
            }

            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (draft.step > 0) {
                    OutlinedButton(
                        onClick = { onChange { it.copy(step = it.step - 1) } },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Border),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Back", color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = { if (draft.isLastStep) onSave() else onChange { it.copy(step = it.step + 1) } },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Primary),
                ) {
                    if (draft.isLastStep) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save record", fontWeight = FontWeight.SemiBold)
                    } else {
                        Text("Next", fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SeverityStep(draft: RecordDraft, onChange: ((RecordDraft) -> RecordDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Column {
            SectionLabel("When did it happen?")
            Spacer(Modifier.height(8.dp))
            DateTimeField(draft.occurredAt) { millis -> onChange { it.copy(occurredAt = millis) } }
        }
        Column {
            SectionLabel("How severe was the pain?")
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${draft.severity}",
                    fontSize = 60.sp,
                    fontWeight = FontWeight.Light,
                    color = severityColor(draft.severity),
                )
                Text(severityLabel(draft.severity), style = MaterialTheme.typography.bodyMedium, color = MutedForeground)
            }
            SeveritySlider(draft.severity) { v -> onChange { it.copy(severity = v) } }
            Row(Modifier.fillMaxWidth()) {
                Text("0 none", style = MaterialTheme.typography.labelSmall, color = MutedForeground, modifier = Modifier.weight(1f))
                Text("10 unbearable", style = MaterialTheme.typography.labelSmall, color = MutedForeground)
            }
        }
        Column {
            SectionLabel("How long did it last?")
            Spacer(Modifier.height(10.dp))
            ChipGroup(DURATIONS, { it == draft.duration }, { d -> onChange { it.copy(duration = d) } })
        }
    }
}

@Composable
private fun ReliefStep(draft: RecordDraft, onChange: ((RecordDraft) -> RecordDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = draft.trackAfter, onCheckedChange = { c -> onChange { it.copy(trackAfter = c) } })
            Text("Track pain level after what I tried", style = MaterialTheme.typography.bodyMedium)
        }
        if (draft.trackAfter) {
            Column {
                SectionLabel("Pain level after")
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${draft.severity} → ", color = MutedForeground)
                    Text(
                        "${draft.severityAfter}",
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Light,
                        color = severityColor(draft.severityAfter),
                    )
                }
                SeveritySlider(draft.severityAfter) { v -> onChange { it.copy(severityAfter = v) } }
            }
        }
        Column {
            SectionLabel("How long did the relief last?")
            Spacer(Modifier.height(10.dp))
            ChipGroup(
                RELIEF_DURATIONS,
                { it == draft.reliefDuration },
                { d -> onChange { it.copy(reliefDuration = if (it.reliefDuration == d) null else d) } },
            )
        }
        Column {
            SectionLabel("What specifically improved?")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = draft.improvedAspect,
                onValueChange = { v -> onChange { it.copy(improvedAspect = v) } },
                placeholder = { Text("e.g. sharpness eased, could walk again") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun NotesStep(draft: RecordDraft, onChange: ((RecordDraft) -> RecordDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column {
            SectionLabel("Notes")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = draft.notes,
                onValueChange = { v -> onChange { it.copy(notes = v) } },
                placeholder = { Text("Anything else worth remembering about this episode") },
                minLines = 5,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Surface(shape = RoundedCornerShape(12.dp), color = Muted, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Summary", fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(4.dp))
                val where = if (draft.locations.isEmpty()) "" else " · " + draft.locations.joinToString(", ")
                Text(
                    "Severity ${draft.severity} (${severityLabel(draft.severity)}) · ${draft.duration}$where",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedForeground,
                )
            }
        }
    }
}

@Composable
fun SeveritySlider(value: Int, onValueChange: (Int) -> Unit) {
    Slider(
        value = value.toFloat(),
        onValueChange = { onValueChange(it.roundToInt()) },
        valueRange = 0f..10f,
        steps = 9,
        colors = SliderDefaults.colors(
            thumbColor = Primary,
            activeTrackColor = Primary,
            inactiveTrackColor = Muted,
            activeTickColor = Primary.copy(alpha = 0f),
            inactiveTickColor = Muted.copy(alpha = 0f),
        ),
    )
}

/** Shows a date and time; tapping it opens a date picker followed by a time picker. */
@Composable
private fun DateTimeField(millis: Long, onChange: (Long) -> Unit) {
    val zone = ZoneId.systemDefault()
    val current = Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()
    var pickDate by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }
    val context = LocalContext.current
    val is24h = android.text.format.DateFormat.is24HourFormat(context)
    val formatter = remember { DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT) }

    Surface(
        onClick = { pickDate = true },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(current.format(formatter), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.CalendarMonth, contentDescription = "Change date and time", tint = MutedForeground)
        }
    }

    if (pickDate) {
        LocalDatePickerDialog(
            initial = current.toLocalDate(),
            onDismiss = { pickDate = false },
            onPick = { d ->
                pickDate = false
                pickedDate = d
            },
        )
    }

    pickedDate?.let { date ->
        val timeState = rememberTimePickerState(current.hour, current.minute, is24h)
        AlertDialog(
            onDismissRequest = { pickedDate = null },
            confirmButton = {
                TextButton(onClick = {
                    val dt = LocalDateTime.of(date.year, date.month, date.dayOfMonth, timeState.hour, timeState.minute)
                    onChange(dt.atZone(zone).toInstant().toEpochMilli())
                    pickedDate = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickedDate = null }) { Text("Cancel") } },
            title = { Text("What time?") },
            text = { TimePicker(state = timeState) },
        )
    }
}
