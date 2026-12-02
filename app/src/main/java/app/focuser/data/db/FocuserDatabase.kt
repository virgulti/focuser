package app.focuser.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.focuser.R

@Database(
    entities = [TaskEntity::class, FocusBlockEntity::class, BreakSuggestionEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class FocuserDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun focusBlockDao(): FocusBlockDao
    abstract fun breakSuggestionDao(): BreakSuggestionDao

    companion object {
        /** v1 -> v2: task weight (TASK-28). Existing tasks keep 100% of their XP. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN weight INTEGER NOT NULL DEFAULT 10")
            }
        }

        fun create(context: Context): FocuserDatabase {
            val app = context.applicationContext
            return Room.databaseBuilder(app, FocuserDatabase::class.java, "focuser.db")
                .addMigrations(MIGRATION_1_2)
                .addCallback(seedCallback(app))
                .build()
        }

        /** Seeds the default break suggestions in the app language at creation time (doc-2 sections 3 and 9-bis). */
        fun seedCallback(context: Context): Callback {
            val app = context.applicationContext
            return object : Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    val now = System.currentTimeMillis()
                    app.resources.getStringArray(R.array.default_break_suggestions).forEach { text ->
                        db.execSQL(
                            "INSERT INTO break_suggestions (text, enabled, createdAt) VALUES (?, 1, ?)",
                            arrayOf<Any>(text, now),
                        )
                    }
                }
            }
        }
    }
}
