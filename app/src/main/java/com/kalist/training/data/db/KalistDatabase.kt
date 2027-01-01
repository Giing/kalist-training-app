package com.kalist.training.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Exercise::class, Template::class, TemplateExercise::class, Session::class, SessionExercise::class, SetLog::class, Food::class, FoodEntry::class],
    version = 4,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class KalistDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun templateDao(): TemplateDao
    abstract fun sessionDao(): SessionDao
    abstract fun foodDao(): FoodDao

    companion object {
        const val NAME = "kalist.db"

        /**
         * Every schema change must bump the version and add a Migration here.
         * Destructive migration is never enabled: losing training history is not acceptable.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE session_exercise ADD COLUMN skipped INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Gym training: weights, warm-ups, AMRAP, supersets, rotations per kind, deload. Additive only. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercise ADD COLUMN loadType TEXT NOT NULL DEFAULT 'BODYWEIGHT'")
                db.execSQL("ALTER TABLE exercise ADD COLUMN muscleGroup TEXT NOT NULL DEFAULT 'OTHER'")
                db.execSQL("ALTER TABLE template ADD COLUMN kind TEXT NOT NULL DEFAULT 'CALISTHENICS'")
                db.execSQL("ALTER TABLE template ADD COLUMN structure TEXT NOT NULL DEFAULT 'CIRCUIT'")
                db.execSQL("ALTER TABLE template ADD COLUMN amrapMinutes INTEGER NOT NULL DEFAULT 12")
                db.execSQL("ALTER TABLE template_exercise ADD COLUMN targetWeight REAL")
                db.execSQL("ALTER TABLE template_exercise ADD COLUMN lastSetAmrap INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE template_exercise ADD COLUMN supersetWithNext INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE session ADD COLUMN kindSnapshot TEXT NOT NULL DEFAULT 'CALISTHENICS'")
                db.execSQL("ALTER TABLE session ADD COLUMN structureSnapshot TEXT NOT NULL DEFAULT 'CIRCUIT'")
                db.execSQL("ALTER TABLE session ADD COLUMN amrapSecondsSnapshot INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE session ADD COLUMN timerEndsAt INTEGER")
                db.execSQL("ALTER TABLE session ADD COLUMN deload INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE session_exercise ADD COLUMN targetWeightSnapshot REAL")
                db.execSQL("ALTER TABLE session_exercise ADD COLUMN lastSetAmrapSnapshot INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE session_exercise ADD COLUMN supersetWithNextSnapshot INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE set_log ADD COLUMN weight REAL")
                db.execSQL("ALTER TABLE set_log ADD COLUMN warmup INTEGER NOT NULL DEFAULT 0")
                // Warm-up and work sets are numbered separately: widen the unique index.
                db.execSQL("DROP INDEX IF EXISTS index_set_log_sessionExerciseId_setIndex")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_set_log_sessionExerciseId_warmup_setIndex ON set_log (sessionExerciseId, warmup, setIndex)")
            }
        }

        /** Food tracker: two new tables, existing data untouched. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                FOOD_V4_SQL.forEach(db::execSQL)
            }
        }

        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
    }
}
