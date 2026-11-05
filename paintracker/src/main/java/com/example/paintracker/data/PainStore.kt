package com.example.paintracker.data

import com.example.paintracker.domain.PainData
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Keeps all records and reflections in one JSON file in the app's private storage.
 * Nothing leaves the device unless the user exports it.
 */
class PainStore(private val file: File) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(): PainData {
        if (!file.exists()) return PainData()
        return try {
            json.decodeFromString(PainData.serializer(), file.readText())
        } catch (e: Exception) {
            PainData()
        }
    }

    /** Writes to a temp file first, then renames, so a crash mid-write can't corrupt the data. */
    fun save(data: PainData) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(PainData.serializer(), data))
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }
}
