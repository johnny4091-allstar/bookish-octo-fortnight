package com.example.paintracker.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.paintracker.domain.InterventionStat
import com.example.paintracker.domain.PainRecord
import com.example.paintracker.domain.REPORT_RANGES
import com.example.paintracker.domain.formatHours
import com.example.paintracker.domain.formatOneDecimal
import com.example.paintracker.domain.interventionStats
import com.example.paintracker.domain.rankByDrop
import com.example.paintracker.domain.rankByHours
import com.example.paintracker.domain.reportRecords
import com.example.paintracker.domain.severityLabel
import com.example.paintracker.domain.toggled
import com.example.paintracker.ui.components.ChipGroup
import com.example.paintracker.ui.components.EmptyState
import com.example.paintracker.ui.components.PainCard
import com.example.paintracker.ui.theme.Border
import com.example.paintracker.ui.theme.MutedForeground
import com.example.paintracker.ui.theme.Primary
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val CHART_DATE = DateTimeFormatter.ofPattern("MMM d")

@Composable
fun ReportsScreen(records: List<PainRecord>) {
    if (records.isEmpty()) {
        Box(Modifier.padding(16.dp)) {
            EmptyState("Nothing to report yet", "Save a few records and your pain trend and best treatments appear here.")
        }
        return
    }

    var days by rememberSaveable { mutableIntStateOf(30) }
    var causes by remember { mutableStateOf(emptyList<String>()) }
    val causeOptions = remember(records) { records.flatMap { it.aggravating }.distinct().sorted() }
    val filtered = remember(records, days, causes) {
        reportRecords(records, days, causes, System.currentTimeMillis())
    }
    val stats = remember(filtered) { interventionStats(filtered) }
    val avg = if (filtered.isEmpty()) 0.0 else filtered.map { it.severity }.average()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            PainCard(padding = 16) {
                val labels = REPORT_RANGES.map { it.label }
                ChipGroup(
                    labels,
                    { label -> REPORT_RANGES.first { it.label == label }.days == days },
                    { label -> days = REPORT_RANGES.first { it.label == label }.days },
                    small = true,
                )
                if (causeOptions.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    ChipGroup(causeOptions, { it in causes }, { causes = causes.toggled(it) }, small = true)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("Records", "${filtered.size}", null, Modifier.weight(1f))
                StatTile(
                    "Average severity",
                    if (filtered.isEmpty()) "—" else formatOneDecimal(avg),
                    if (filtered.isEmpty()) null else severityLabel(avg.roundToInt()),
                    Modifier.weight(1f),
                )
            }
        }
        item {
            PainCard(padding = 16) {
                Text("Pain over time", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                val sorted = filtered.sortedBy { it.occurredAt }
                if (sorted.size < 2) {
                    Text(
                        "Log at least two records in this range to see a trend.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedForeground,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    )
                } else {
                    Spacer(Modifier.height(16.dp))
                    TrendChart(sorted)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LegendSwatch(dashed = false)
                        Text(" Before", style = MaterialTheme.typography.labelSmall, color = MutedForeground)
                        Spacer(Modifier.width(16.dp))
                        LegendSwatch(dashed = true)
                        Text(" After", style = MaterialTheme.typography.labelSmall, color = MutedForeground)
                    }
                }
            }
        }
        item {
            RankingCard(
                "Biggest pain drop",
                rankByDrop(stats),
                "Track your pain level after an intervention to rank what works.",
            ) { "−${formatOneDecimal(it.avgDrop)} pts" }
        }
        item {
            RankingCard(
                "Longest lasting relief",
                rankByHours(stats),
                "Add a relief duration to your records to rank them here.",
            ) { formatHours(it.avgHours) }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, sub: String?, modifier: Modifier) {
    PainCard(modifier = modifier, padding = 16) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MutedForeground, letterSpacing = 0.8.sp)
        Text(value, fontSize = 30.sp, fontWeight = FontWeight.Light, modifier = Modifier.padding(top = 4.dp))
        if (sub != null) Text(sub, style = MaterialTheme.typography.labelSmall, color = MutedForeground)
    }
}

@Composable
private fun RankingCard(
    title: String,
    stats: List<InterventionStat>,
    emptyText: String,
    value: (InterventionStat) -> String,
) {
    PainCard(padding = 16) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        if (stats.isEmpty()) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = MutedForeground)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                stats.take(6).forEachIndexed { i, s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", style = MaterialTheme.typography.labelSmall, color = MutedForeground, modifier = Modifier.width(20.dp))
                        Text(
                            s.name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(value(s), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendSwatch(dashed: Boolean) {
    Canvas(Modifier.size(width = 18.dp, height = 8.dp)) {
        drawLine(
            color = if (dashed) MutedForeground else Primary,
            start = Offset(0f, size.height / 2),
            end = Offset(size.width, size.height / 2),
            strokeWidth = 2.dp.toPx(),
            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())) else null,
        )
    }
}

/** Line chart of severity (solid) and severity-after (dashed) on a fixed 0–10 axis. */
@Composable
private fun TrendChart(records: List<PainRecord>) {
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 11.sp, color = MutedForeground)
    val zone = ZoneId.systemDefault()
    val dates = records.map { Instant.ofEpochMilli(it.occurredAt).atZone(zone).format(CHART_DATE) }

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(220.dp),
    ) {
        val left = 24.dp.toPx()
        val bottom = 22.dp.toPx()
        val top = 6.dp.toPx()
        val right = 8.dp.toPx()
        val w = size.width - left - right
        val h = size.height - top - bottom
        fun x(i: Int) = left + if (records.size == 1) w / 2 else w * i / (records.size - 1)
        fun y(v: Int) = top + h * (1f - v / 10f)

        // Grid and y-axis labels.
        for (v in 0..10 step 2) {
            drawLine(Border, Offset(left, y(v)), Offset(left + w, y(v)), strokeWidth = 1.dp.toPx())
            val m = measurer.measure("$v", labelStyle)
            drawText(m, topLeft = Offset(left - m.size.width - 6.dp.toPx(), y(v) - m.size.height / 2))
        }

        // X-axis labels: first, middle and last points.
        val labelIdx = listOf(0, records.lastIndex / 2, records.lastIndex).distinct()
        labelIdx.forEach { i ->
            val m = measurer.measure(dates[i], labelStyle)
            val cx = (x(i) - m.size.width / 2).coerceIn(0f, size.width - m.size.width)
            drawText(m, topLeft = Offset(cx, size.height - m.size.height))
        }

        // "After" line, connecting only the points that have a value.
        val after = records.mapIndexedNotNull { i, r -> r.severityAfter?.let { Offset(x(i), y(it)) } }
        if (after.size >= 2) {
            val p = Path().apply {
                moveTo(after[0].x, after[0].y)
                after.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(
                p,
                MutedForeground,
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                ),
            )
        }

        // "Before" line with dots.
        val points = records.mapIndexed { i, r -> Offset(x(i), y(r.severity)) }
        val path = Path().apply {
            moveTo(points[0].x, points[0].y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(path, Primary, style = Stroke(width = 2.5.dp.toPx()))
        points.forEach { drawCircle(Primary, radius = 3.dp.toPx(), center = it) }
    }
}
