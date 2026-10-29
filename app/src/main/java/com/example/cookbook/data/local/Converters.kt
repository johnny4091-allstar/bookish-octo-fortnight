package com.example.cookbook.data.local

import androidx.room.TypeConverter
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class Converters {
    private val serializer = ListSerializer(String.serializer())

    @TypeConverter
    fun tagsToString(tags: List<String>): String = Json.encodeToString(serializer, tags)

    @TypeConverter
    fun stringToTags(value: String): List<String> =
        runCatching { Json.decodeFromString(serializer, value) }.getOrDefault(emptyList())
}
