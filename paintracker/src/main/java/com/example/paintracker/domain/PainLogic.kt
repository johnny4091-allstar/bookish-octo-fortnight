package com.example.paintracker.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val DAY_MS = 86_400_000L

/** One-line outcome summary, e.g. "Pain 7 → 3 · Relief 1-4hrs · could walk again". */
fun recordSummary(r: PainRecord): String {
    val parts = mutableListOf<String>()
    if (r.severityAfter != null) parts += "Pain ${r.severity} → ${r.severityAfter}"
    if (r.reliefDuration != null) parts += "Relief ${r.reliefDuration}"
    if (r.improvedAspect.isNotBlank()) parts += r.improvedAspect.trim()
    return parts.joinToString(" · ")
}

fun countSince(records: List<PainRecord>, days: Int, now: Long): Int {
    val cutoff = now - days * DAY_MS
    return records.count { it.occurredAt >= cutoff }
}

// ---------- CSV export ----------

private val CSV_HEADERS = listOf(
    "Date/time", "Severity", "Duration", "Locations", "Symptoms", "Aggravating factors",
    "Alleviating factors", "Medications", "Severity after", "Relief duration",
    "What improved", "Notes",
)

private val CSV_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)

internal fun csvEscape(v: Any?): String {
    val s = v?.toString() ?: ""
    return if (s.any { it == '"' || it == ',' || it == '\n' || it == '\r' }) {
        "\"" + s.replace("\"", "\"\"") + "\""
    } else {
        s
    }
}

fun toCsv(records: List<PainRecord>, zone: ZoneId = ZoneId.systemDefault()): String {
    val rows = records.map { r ->
        listOf(
            CSV_TIME.format(Instant.ofEpochMilli(r.occurredAt).atZone(zone)),
            r.severity,
            r.duration,
            r.locations.joinToString("; "),
            r.symptoms.joinToString("; "),
            r.aggravating.joinToString("; "),
            r.alleviating.joinToString("; "),
            r.medications.joinToString("; "),
            r.severityAfter,
            r.reliefDuration,
            r.improvedAspect,
            r.notes,
        ).joinToString(",") { csvEscape(it) }
    }
    return (listOf(CSV_HEADERS.joinToString(",")) + rows).joinToString("\n")
}

// ---------- Intervention insights ----------

data class InterventionStat(
    val name: String,
    val count: Int,
    /** Average points the pain dropped (0 if never tracked). */
    val avgDrop: Double,
    /** Average hours the relief lasted (0 if never tracked). */
    val avgHours: Double,
)

fun interventionStats(records: List<PainRecord>): List<InterventionStat> {
    class Bucket(var count: Int = 0, val drops: MutableList<Int> = mutableListOf(), val hours: MutableList<Double> = mutableListOf())

    val map = linkedMapOf<String, Bucket>()
    for (r in records) {
        for (name in r.alleviating + r.medications) {
            if (name == "None") continue
            val b = map.getOrPut(name) { Bucket() }
            b.count += 1
            r.severityAfter?.let { b.drops += r.severity - it }
            r.reliefDuration?.let { RELIEF_HOURS[it] }?.let { b.hours += it }
        }
    }
    return map.map { (name, b) ->
        InterventionStat(
            name = name,
            count = b.count,
            avgDrop = if (b.drops.isEmpty()) 0.0 else b.drops.average(),
            avgHours = if (b.hours.isEmpty()) 0.0 else b.hours.average(),
        )
    }
}

/** Interventions ranked by biggest average pain drop. */
fun rankByDrop(stats: List<InterventionStat>) = stats.filter { it.avgDrop > 0 }.sortedByDescending { it.avgDrop }

/** Interventions ranked by longest average relief. */
fun rankByHours(stats: List<InterventionStat>) = stats.filter { it.avgHours > 0 }.sortedByDescending { it.avgHours }

private fun oneDecimal(v: Double): String = String.format(Locale.US, "%.1f", v).removeSuffix(".0")

fun formatHours(h: Double): String = when {
    h <= 0 -> "—"
    h < 1 -> "under 1 hr"
    h < 24 -> "${oneDecimal(h)} hrs"
    else -> "${oneDecimal(h / 24)} days"
}

fun formatOneDecimal(v: Double): String = String.format(Locale.US, "%.1f", v)

// ---------- Reports ----------

data class ReportRange(val label: String, val days: Int)

val REPORT_RANGES = listOf(
    ReportRange("7 days", 7),
    ReportRange("30 days", 30),
    ReportRange("90 days", 90),
    ReportRange("All time", 0),
)

fun reportRecords(records: List<PainRecord>, days: Int, causes: List<String>, now: Long): List<PainRecord> {
    val cutoff = if (days > 0) now - days * DAY_MS else Long.MIN_VALUE
    return records.filter { r ->
        r.occurredAt >= cutoff && (causes.isEmpty() || r.aggravating.any { it in causes })
    }
}

// ---------- History filters ----------

data class HistoryFilters(
    val search: String = "",
    val minSeverity: Int = 0,
    val maxSeverity: Int = 10,
    val locations: List<String> = emptyList(),
    val aggravating: List<String> = emptyList(),
    val interventions: List<String> = emptyList(),
    val durations: List<String> = emptyList(),
) {
    val isActive: Boolean
        get() = search.isNotBlank() || minSeverity != 0 || maxSeverity != 10 ||
            locations.isNotEmpty() || aggravating.isNotEmpty() ||
            interventions.isNotEmpty() || durations.isNotEmpty()
}

fun applyFilters(records: List<PainRecord>, f: HistoryFilters): List<PainRecord> {
    val q = f.search.trim().lowercase()
    return records.filter { r ->
        if (r.severity < f.minSeverity || r.severity > f.maxSeverity) return@filter false
        if (f.locations.isNotEmpty() && r.locations.none { it in f.locations }) return@filter false
        if (f.aggravating.isNotEmpty() && r.aggravating.none { it in f.aggravating }) return@filter false
        if (f.interventions.isNotEmpty() && (r.alleviating + r.medications).none { it in f.interventions }) return@filter false
        if (f.durations.isNotEmpty() && r.duration !in f.durations) return@filter false
        if (q.isNotEmpty()) {
            val hay = (listOf(r.notes, r.improvedAspect) + r.locations + r.symptoms + r.aggravating +
                r.alleviating + r.medications).joinToString(" ").lowercase()
            if (q !in hay) return@filter false
        }
        true
    }
}

// ---------- Record wizard draft ----------

val RECORD_STEPS = listOf("Severity", "Locations", "Symptoms", "Aggravating", "Alleviating", "Relief", "Notes")

data class RecordDraft(
    val step: Int = 0,
    val occurredAt: Long,
    val severity: Int = 5,
    val duration: String = "1-4 hours",
    val locations: List<String> = emptyList(),
    val symptoms: List<String> = emptyList(),
    val aggravating: List<String> = emptyList(),
    val alleviating: List<String> = emptyList(),
    val medications: List<String> = emptyList(),
    val trackAfter: Boolean = false,
    val severityAfter: Int = 3,
    val reliefDuration: String? = null,
    val improvedAspect: String = "",
    val notes: String = "",
) {
    val isLastStep: Boolean get() = step == RECORD_STEPS.lastIndex

    fun toRecord(id: String) = PainRecord(
        id = id,
        occurredAt = occurredAt,
        severity = severity,
        duration = duration,
        locations = locations,
        symptoms = symptoms,
        aggravating = aggravating,
        alleviating = alleviating,
        medications = medications,
        severityAfter = if (trackAfter) severityAfter else null,
        reliefDuration = reliefDuration,
        improvedAspect = improvedAspect.trim(),
        notes = notes.trim(),
    )
}
