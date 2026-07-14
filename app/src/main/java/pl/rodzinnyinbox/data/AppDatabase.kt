package pl.rodzinnyinbox.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@TypeConverters(CategoryListConverter::class)
@Database(
    entities = [Task::class, CustomCategory::class],
    version = 4,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun categoryDao(): CategoryDao
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `custom_categories` " +
            "(`name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`name`))"
        )
    }
}

// Migracja: category (single) → categories (comma-separated list)
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE tasks_new (
                id TEXT NOT NULL PRIMARY KEY,
                title TEXT NOT NULL,
                details TEXT,
                categories TEXT NOT NULL DEFAULT 'INNE',
                priority TEXT NOT NULL DEFAULT 'NORMALNE',
                source TEXT NOT NULL DEFAULT 'RECZNE',
                rawSource TEXT,
                dueAt INTEGER,
                reminderLevel TEXT NOT NULL DEFAULT 'BRAK',
                status TEXT NOT NULL DEFAULT 'OTWARTE',
                createdAt INTEGER NOT NULL,
                completedAt INTEGER
            )
        """.trimIndent())
        db.execSQL("""
            INSERT INTO tasks_new (id, title, details, categories, priority, source, rawSource, dueAt, reminderLevel, status, createdAt, completedAt)
            SELECT id, title, details, COALESCE(category, 'INNE'), priority, source, rawSource, dueAt, reminderLevel, status, createdAt, completedAt
            FROM tasks
        """.trimIndent())
        db.execSQL("DROP TABLE tasks")
        db.execSQL("ALTER TABLE tasks_new RENAME TO tasks")
    }
}

// Migracja: dodanie kolumny attachmentPaths
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tasks ADD COLUMN attachmentPaths TEXT NOT NULL DEFAULT ''")
    }
}
