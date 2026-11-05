package com.example.paintracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.paintracker.ui.theme.Accent
import com.example.paintracker.ui.theme.Border
import com.example.paintracker.ui.theme.CardColor
import com.example.paintracker.ui.theme.Muted
import com.example.paintracker.ui.theme.MutedForeground
import com.example.paintracker.ui.theme.Primary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** White rounded card with a hairline border, like the web app's cards. */
@Composable
fun PainCard(
    modifier: Modifier = Modifier,
    padding: Int = 18,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = CardColor,
        border = BorderStroke(1.dp, Border),
        shadowElevation = 1.dp,
    ) {
        Column(Modifier.padding(padding.dp), content = content)
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        color = MutedForeground,
    )
}

@Composable
fun SelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    small: Boolean = false,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) Accent else CardColor,
        border = BorderStroke(1.dp, if (selected) Primary else Border),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(
                horizontal = if (small) 12.dp else 15.dp,
                vertical = if (small) 6.dp else 9.dp,
            ),
            style = if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun ChipGroup(
    options: List<String>,
    isSelected: (String) -> Boolean,
    onClick: (String) -> Unit,
    small: Boolean = false,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { o -> SelectChip(o, isSelected(o), { onClick(o) }, small) }
    }
}

/** A labelled multi-select chip list. */
@Composable
fun MultiPicker(
    title: String,
    options: List<String>,
    selected: List<String>,
    onToggle: (String) -> Unit,
) {
    Column {
        SectionLabel(title)
        Spacer(Modifier.height(10.dp))
        ChipGroup(options, { it in selected }, onToggle)
    }
}

@Composable
fun Tag(text: String) {
    Surface(shape = CircleShape, color = Muted) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MutedForeground,
        )
    }
}

@Composable
fun EmptyState(title: String, body: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = CardColor,
        border = BorderStroke(1.dp, Border),
    ) {
        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MutedForeground,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Material date picker dialog working in local dates. */
@Composable
fun LocalDatePickerDialog(
    initial: LocalDate,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = state.selectedDateMillis
                if (millis != null) {
                    onPick(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                } else {
                    onDismiss()
                }
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DatePicker(state = state)
    }
}
