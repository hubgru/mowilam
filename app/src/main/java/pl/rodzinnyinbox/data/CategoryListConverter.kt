package pl.rodzinnyinbox.data

import androidx.room.TypeConverter

class CategoryListConverter {
    @TypeConverter
    fun fromString(value: String): List<String> =
        if (value.isBlank()) listOf(Category.INNE.name)
        else value.split(",").map { it.trim() }.filter { it.isNotBlank() }

    @TypeConverter
    fun toStoredString(list: List<String>): String =
        list.ifEmpty { listOf(Category.INNE.name) }.joinToString(",")
}
