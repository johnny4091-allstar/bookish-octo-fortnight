package com.example.paintracker.domain

import kotlinx.serialization.Serializable

val DURATIONS = listOf(
    "Momentary",
    "Under 1 hour",
    "1-4 hours",
    "4-12 hours",
    "12-24 hours",
    "All day",
    "Constant",
)

/** Relief durations and the hours each one counts as when averaging. */
val RELIEF_HOURS: Map<String, Double> = linkedMapOf(
    "<1hr" to 0.5,
    "1-4hrs" to 2.5,
    "4-12hrs" to 8.0,
    "12-24hrs" to 18.0,
    "1+ days" to 36.0,
)
val RELIEF_DURATIONS: List<String> = RELIEF_HOURS.keys.toList()

val LOCATIONS = listOf(
    "Head", "Neck", "Shoulder (left)", "Shoulder (right)", "Upper back", "Lower back",
    "Chest", "Abdomen", "Hip", "Knee (left)", "Knee (right)", "Ankle", "Foot", "Wrist",
    "Hand", "Whole body",
)

val SYMPTOMS = listOf(
    "Aching", "Burning", "Sharp", "Stabbing", "Throbbing", "Tingling", "Numbness",
    "Stiffness", "Cramping", "Swelling", "Fatigue", "Nausea",
)

val AGGRAVATING = listOf(
    "Sitting", "Standing", "Walking", "Lifting", "Bending", "Exercise", "Stress",
    "Poor sleep", "Weather", "Screen time", "Driving", "Unknown",
)

val ALLEVIATING = listOf(
    "Rest", "Sleep", "Stretching", "Heat", "Ice", "Massage", "Walking", "Meditation",
    "Physiotherapy", "Distraction",
)

val MEDICATIONS = listOf(
    "Ibuprofen", "Paracetamol", "Naproxen", "Aspirin", "Muscle relaxant", "Topical cream",
    "Prescription opioid", "None",
)

val DAY_RATINGS = listOf("Great", "Good", "Okay", "Poor", "Terrible")

@Serializable
data class PainRecord(
    val id: String,
    /** Epoch milliseconds. */
    val occurredAt: Long,
    /** 0–10. */
    val severity: Int,
    val duration: String,
    val locations: List<String>,
    val symptoms: List<String> = emptyList(),
    val aggravating: List<String> = emptyList(),
    val alleviating: List<String> = emptyList(),
    val medications: List<String> = emptyList(),
    val severityAfter: Int? = null,
    val reliefDuration: String? = null,
    val improvedAspect: String = "",
    val notes: String = "",
)

@Serializable
data class Reflection(
    val id: String,
    /** yyyy-MM-dd */
    val date: String,
    val rating: String,
    /** 0–10, ability to function. */
    val functionLevel: Int,
    val notes: String = "",
)

@Serializable
data class PainData(
    val records: List<PainRecord> = emptyList(),
    val reflections: List<Reflection> = emptyList(),
)

enum class SeverityBand { Mild, Moderate, High, Severe }

fun severityLabel(v: Int): String = when {
    v <= 0 -> "No pain"
    v <= 2 -> "Mild"
    v <= 4 -> "Uncomfortable"
    v <= 6 -> "Moderate"
    v <= 8 -> "Severe"
    else -> "Unbearable"
}

fun severityBand(v: Int): SeverityBand = when {
    v <= 2 -> SeverityBand.Mild
    v <= 4 -> SeverityBand.Moderate
    v <= 7 -> SeverityBand.High
    else -> SeverityBand.Severe
}

fun <T> List<T>.toggled(value: T): List<T> = if (value in this) this - value else this + value
