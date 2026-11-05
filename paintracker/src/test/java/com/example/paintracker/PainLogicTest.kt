package com.example.paintracker

import com.example.paintracker.data.PainStore
import com.example.paintracker.domain.HistoryFilters
import com.example.paintracker.domain.PainData
import com.example.paintracker.domain.PainRecord
import com.example.paintracker.domain.RecordDraft
import com.example.paintracker.domain.Reflection
import com.example.paintracker.domain.applyFilters
import com.example.paintracker.domain.countSince
import com.example.paintracker.domain.csvEscape
import com.example.paintracker.domain.formatHours
import com.example.paintracker.domain.interventionStats
import com.example.paintracker.domain.rankByDrop
import com.example.paintracker.domain.rankByHours
import com.example.paintracker.domain.recordSummary
import com.example.paintracker.domain.reportRecords
import com.example.paintracker.domain.severityLabel
import com.example.paintracker.domain.toCsv
import com.example.paintracker.domain.toggled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.ZoneOffset

class PainLogicTest {
    private val day = 86_400_000L
    private val now = 1_800_000_000_000L

    private fun record(
        id: String = "r",
        at: Long = now,
        severity: Int = 6,
        duration: String = "1-4 hours",
        locations: List<String> = listOf("Lower back"),
        aggravating: List<String> = emptyList(),
        alleviating: List<String> = emptyList(),
        medications: List<String> = emptyList(),
        after: Int? = null,
        relief: String? = null,
        notes: String = "",
    ) = PainRecord(
        id = id, occurredAt = at, severity = severity, duration = duration, locations = locations,
        aggravating = aggravating, alleviating = alleviating, medications = medications,
        severityAfter = after, reliefDuration = relief, notes = notes,
    )

    @Test
    fun severityLabels() {
        assertEquals("No pain", severityLabel(0))
        assertEquals("Mild", severityLabel(2))
        assertEquals("Uncomfortable", severityLabel(4))
        assertEquals("Moderate", severityLabel(5))
        assertEquals("Severe", severityLabel(8))
        assertEquals("Unbearable", severityLabel(10))
    }

    @Test
    fun summaryJoinsOutcomeParts() {
        val r = record(severity = 7, after = 3, relief = "1-4hrs").copy(improvedAspect = " could walk ")
        assertEquals("Pain 7 → 3 · Relief 1-4hrs · could walk", recordSummary(r))
        assertEquals("", recordSummary(record()))
    }

    @Test
    fun interventionStatsAverageDropAndHoursAndSkipNone() {
        val records = listOf(
            record(severity = 8, after = 4, relief = "4-12hrs", alleviating = listOf("Heat"), medications = listOf("Ibuprofen")),
            record(severity = 6, after = 4, relief = "<1hr", alleviating = listOf("Heat"), medications = listOf("None")),
            record(severity = 5, alleviating = listOf("Ice")),
        )
        val stats = interventionStats(records).associateBy { it.name }
        assertFalse("None" in stats)
        assertEquals(2, stats.getValue("Heat").count)
        assertEquals(3.0, stats.getValue("Heat").avgDrop, 1e-9)
        assertEquals(4.25, stats.getValue("Heat").avgHours, 1e-9)
        assertEquals(4.0, stats.getValue("Ibuprofen").avgDrop, 1e-9)
        assertEquals(0.0, stats.getValue("Ice").avgDrop, 1e-9)

        assertEquals(listOf("Ibuprofen", "Heat"), rankByDrop(stats.values.toList()).map { it.name })
        assertEquals(listOf("Ibuprofen", "Heat"), rankByHours(stats.values.toList()).map { it.name })
    }

    @Test
    fun formatHoursMatchesWebApp() {
        assertEquals("—", formatHours(0.0))
        assertEquals("under 1 hr", formatHours(0.5))
        assertEquals("8 hrs", formatHours(8.0))
        assertEquals("4.3 hrs", formatHours(4.25))
        assertEquals("1.5 days", formatHours(36.0))
    }

    @Test
    fun csvEscapesAndFormats() {
        assertEquals("plain", csvEscape("plain"))
        assertEquals("\"a, b\"", csvEscape("a, b"))
        assertEquals("\"say \"\"hi\"\"\"", csvEscape("say \"hi\""))
        assertEquals("", csvEscape(null))

        val csv = toCsv(
            listOf(record(at = 0L, locations = listOf("Head", "Neck"), notes = "line1\nline2")),
            ZoneOffset.UTC,
        )
        val lines = csv.split("\n")
        assertTrue(lines[0].startsWith("Date/time,Severity,Duration"))
        assertTrue(lines[1].startsWith("1970-01-01 00:00,6,1-4 hours,Head; Neck,"))
        assertTrue(csv.endsWith("\"line1\nline2\""))
    }

    @Test
    fun historyFilters() {
        val a = record(id = "a", severity = 2, locations = listOf("Head"), aggravating = listOf("Stress"), notes = "after work")
        val b = record(id = "b", severity = 8, locations = listOf("Knee (left)"), medications = listOf("Ibuprofen"), duration = "All day")
        val all = listOf(a, b)

        assertFalse(HistoryFilters().isActive)
        assertEquals(all, applyFilters(all, HistoryFilters()))
        assertEquals(listOf(b), applyFilters(all, HistoryFilters(minSeverity = 5)))
        assertEquals(listOf(a), applyFilters(all, HistoryFilters(locations = listOf("Head"))))
        assertEquals(listOf(a), applyFilters(all, HistoryFilters(aggravating = listOf("Stress"))))
        assertEquals(listOf(b), applyFilters(all, HistoryFilters(interventions = listOf("Ibuprofen"))))
        assertEquals(listOf(b), applyFilters(all, HistoryFilters(durations = listOf("All day"))))
        assertEquals(listOf(a), applyFilters(all, HistoryFilters(search = "WORK")))
        assertEquals(listOf(b), applyFilters(all, HistoryFilters(search = "ibup")))
        assertTrue(HistoryFilters(search = "x").isActive)
    }

    @Test
    fun reportRangeAndCauseFilter() {
        val recent = record(id = "recent", at = now - 2 * day, aggravating = listOf("Sitting"))
        val old = record(id = "old", at = now - 40 * day, aggravating = listOf("Stress"))
        val all = listOf(recent, old)
        assertEquals(listOf(recent), reportRecords(all, 30, emptyList(), now))
        assertEquals(all, reportRecords(all, 0, emptyList(), now))
        assertEquals(listOf(old), reportRecords(all, 0, listOf("Stress"), now))
        assertEquals(1, countSince(all, 7, now))
    }

    @Test
    fun draftToRecordOnlyKeepsAfterWhenTracked() {
        val draft = RecordDraft(occurredAt = now, severity = 7, severityAfter = 2, locations = listOf("Neck"), notes = "  hi ")
        assertNull(draft.toRecord("x").severityAfter)
        val tracked = draft.copy(trackAfter = true).toRecord("x")
        assertEquals(2, tracked.severityAfter)
        assertEquals("hi", tracked.notes)
        assertEquals(listOf("a", "b"), listOf("a").toggled("b"))
        assertEquals(listOf("b"), listOf("a", "b").toggled("a"))
    }

    @Test
    fun storeRoundTripsAndToleratesBadFiles() {
        val dir = Files.createTempDirectory("pain").toFile()
        val file = File(dir, "data.json")
        val store = PainStore(file)
        assertEquals(PainData(), store.load())

        val data = PainData(
            records = listOf(record(after = 3, relief = "1+ days")),
            reflections = listOf(Reflection("f", "2026-11-05", "Good", 7, "ok")),
        )
        store.save(data)
        assertEquals(data, store.load())

        file.writeText("{not json")
        assertEquals(PainData(), store.load())
        dir.deleteRecursively()
    }
}
