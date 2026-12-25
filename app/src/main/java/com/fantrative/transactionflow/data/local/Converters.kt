package com.fantrative.transactionflow.data.local

import androidx.room.TypeConverter
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Konversi tipe kompleks (list) ke JSON string untuk kolom Room. */
class Converters {

    private val json = Json { ignoreUnknownKeys = true }

    // ---------------- List<String> ----------------

    @TypeConverter
    fun fromStringList(value: List<String>?): String =
        json.encodeToString(ListSerializer(String.serializer()), value.orEmpty())

    @TypeConverter
    fun toStringList(value: String?): List<String> =
        value?.let {
            runCatching { json.decodeFromString(ListSerializer(String.serializer()), it) }.getOrNull()
        } ?: emptyList()

    // ---------------- List<SplitPartColumn> ----------------

    @TypeConverter
    fun fromSplitParts(value: List<SplitPartColumn>?): String =
        json.encodeToString(ListSerializer(SplitPartColumn.serializer()), value.orEmpty())

    @TypeConverter
    fun toSplitParts(value: String?): List<SplitPartColumn> =
        value?.let {
            runCatching { json.decodeFromString(ListSerializer(SplitPartColumn.serializer()), it) }.getOrNull()
        } ?: emptyList()
}
