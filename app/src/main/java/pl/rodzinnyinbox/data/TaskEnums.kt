package pl.rodzinnyinbox.data

enum class Category {
    ZAKUPY, SPRZATANIE, DOM, DZIECKO, MALZENSTWO, INNE;

    companion object {
        fun fromString(value: String): Category =
            entries.firstOrNull { it.name == value } ?: INNE
    }
}

enum class Priority {
    PILNE, NORMALNE, KIEDYS;

    fun sortOrder(): Int = when (this) {
        PILNE -> 0
        NORMALNE -> 1
        KIEDYS -> 2
    }

    companion object {
        fun fromString(value: String): Priority =
            entries.firstOrNull { it.name == value } ?: NORMALNE
    }
}

enum class ReminderLevel {
    BRAK, STANDARD, ALARM;

    companion object {
        fun fromString(value: String): ReminderLevel =
            entries.firstOrNull { it.name == value } ?: BRAK
    }
}

enum class TaskStatus {
    OTWARTE, ZROBIONE, ODLOZONE, NIEPRZETWORZONE;

    companion object {
        fun fromString(value: String): TaskStatus =
            entries.firstOrNull { it.name == value } ?: OTWARTE
    }
}

enum class TaskSource {
    RECZNE, GLOS, SCREENSHOT, TEKST;
}
