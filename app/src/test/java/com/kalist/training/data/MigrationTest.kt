package com.kalist.training.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.kalist.training.data.db.KalistDatabase
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), KalistDatabase::class.java)

    @Test
    fun migrate1To2KeepsDataAndAddsSkipped() {
        helper.createDatabase(DB, 1).apply {
            execSQL("INSERT INTO exercise (id, name, targetType, perSide, equipment, archived, createdAt) VALUES (1, 'Push-ups', 'REPS', 0, 'NONE', 0, 0)")
            execSQL("INSERT INTO session (id, templateId, templateNameSnapshot, templateColorSnapshot, date, status, roundsSnapshot, restSecondsSnapshot, cursorStep) VALUES (1, NULL, 'A', 0, 20000, 'COMPLETED', 3, 90, 0)")
            execSQL("INSERT INTO session_exercise (id, sessionId, exerciseId, position, targetSetsSnapshot, targetMinSnapshot, targetMaxSnapshot) VALUES (1, 1, 1, 0, 3, 6, 12)")
            execSQL("INSERT INTO set_log (id, sessionExerciseId, setIndex, value, completedAt) VALUES (1, 1, 1, 8, 0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB, 2, true, KalistDatabase.MIGRATION_1_2)
        db.query("SELECT skipped FROM session_exercise WHERE id = 1").use {
            assertThat(it.moveToFirst()).isTrue()
            assertThat(it.getInt(0)).isEqualTo(0)
        }
        db.query("SELECT value FROM set_log WHERE id = 1").use {
            it.moveToFirst()
            assertThat(it.getInt(0)).isEqualTo(8)
        }
    }

    /** A v2 database (the version on users' phones before gym training) keeps every row through 2 -> 3. */
    @Test
    fun migrate2To3KeepsRecordedTrainingAndAddsDefaults() {
        helper.createDatabase(DB3, 2).apply {
            execSQL("INSERT INTO exercise (id, name, targetType, perSide, equipment, archived, createdAt) VALUES (1, 'Pompes', 'REPS', 0, 'NONE', 0, 0)")
            execSQL("INSERT INTO template (id, name, colorArgb, rounds, restSeconds, inRotation, createdAt) VALUES (1, 'A', 5, 3, 90, 1, 0)")
            execSQL("INSERT INTO template_exercise (id, templateId, exerciseId, position, targetSets, targetMin, targetMax) VALUES (1, 1, 1, 0, 3, 6, 12)")
            execSQL("INSERT INTO session (id, templateId, templateNameSnapshot, templateColorSnapshot, date, status, rpe, notes, roundsSnapshot, restSecondsSnapshot, cursorStep) VALUES (1, 1, 'A', 5, 20000, 'COMPLETED', 7, 'Bien', 3, 90, 0)")
            execSQL("INSERT INTO session_exercise (id, sessionId, exerciseId, position, variant, targetSetsSnapshot, targetMinSnapshot, targetMaxSnapshot, skipped) VALUES (1, 1, 1, 0, 'Genoux', 3, 6, 12, 0)")
            execSQL("INSERT INTO set_log (id, sessionExerciseId, setIndex, value, completedAt) VALUES (1, 1, 1, 8, 0)")
            execSQL("INSERT INTO set_log (id, sessionExerciseId, setIndex, value, completedAt) VALUES (2, 1, 2, 7, 0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB3, 3, true, KalistDatabase.MIGRATION_2_3)
        db.query("SELECT name, loadType, muscleGroup FROM exercise WHERE id = 1").use {
            assertThat(it.moveToFirst()).isTrue()
            assertThat(it.getString(0)).isEqualTo("Pompes")
            assertThat(it.getString(1)).isEqualTo("BODYWEIGHT")
            assertThat(it.getString(2)).isEqualTo("OTHER")
        }
        db.query("SELECT kind, structure, amrapMinutes, inRotation FROM template WHERE id = 1").use {
            it.moveToFirst()
            assertThat(it.getString(0)).isEqualTo("CALISTHENICS")
            assertThat(it.getString(1)).isEqualTo("CIRCUIT")
            assertThat(it.getInt(2)).isEqualTo(12)
            assertThat(it.getInt(3)).isEqualTo(1)
        }
        db.query("SELECT rpe, notes, structureSnapshot, deload, timerEndsAt FROM session WHERE id = 1").use {
            it.moveToFirst()
            assertThat(it.getInt(0)).isEqualTo(7)
            assertThat(it.getString(1)).isEqualTo("Bien")
            assertThat(it.getString(2)).isEqualTo("CIRCUIT")
            assertThat(it.getInt(3)).isEqualTo(0)
            assertThat(it.isNull(4)).isTrue()
        }
        db.query("SELECT variant, targetWeightSnapshot, lastSetAmrapSnapshot FROM session_exercise WHERE id = 1").use {
            it.moveToFirst()
            assertThat(it.getString(0)).isEqualTo("Genoux")
            assertThat(it.isNull(1)).isTrue()
            assertThat(it.getInt(2)).isEqualTo(0)
        }
        db.query("SELECT value, weight, warmup FROM set_log ORDER BY setIndex").use {
            assertThat(it.count).isEqualTo(2)
            it.moveToFirst()
            assertThat(it.getInt(0)).isEqualTo(8)
            assertThat(it.isNull(1)).isTrue()
            assertThat(it.getInt(2)).isEqualTo(0)
        }
        // A warm-up can now share the set number of a work set.
        db.execSQL("INSERT INTO set_log (sessionExerciseId, setIndex, value, completedAt, weight, warmup) VALUES (1, 1, 10, 0, 20.0, 1)")
        db.query("SELECT COUNT(*) FROM set_log").use { it.moveToFirst(); assertThat(it.getInt(0)).isEqualTo(3) }
    }

    /** Opening a v1 database runs every migration in a row. */
    @Test
    fun migrate1To3() {
        helper.createDatabase(DB13, 1).apply {
            execSQL("INSERT INTO exercise (id, name, targetType, perSide, equipment, archived, createdAt) VALUES (1, 'Push-ups', 'REPS', 0, 'NONE', 0, 0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB13, 3, true, *KalistDatabase.MIGRATIONS)
        db.query("SELECT name FROM exercise").use { it.moveToFirst(); assertThat(it.getString(0)).isEqualTo("Push-ups") }
    }

    /** A v3 database (gym update) keeps every row through 3 -> 4; the food tables start empty and usable. */
    @Test
    fun migrate3To4KeepsTrainingAndAddsFoodTables() {
        helper.createDatabase(DB34, 3).apply {
            execSQL("INSERT INTO exercise (id, name, targetType, perSide, equipment, archived, createdAt, loadType, muscleGroup) VALUES (1, 'Bench press', 'REPS', 0, 'BARBELL', 0, 0, 'EXTERNAL', 'CHEST')")
            execSQL("INSERT INTO session (id, templateId, templateNameSnapshot, templateColorSnapshot, date, status, roundsSnapshot, restSecondsSnapshot, cursorStep) VALUES (1, NULL, 'Gym A', 0, 20000, 'COMPLETED', 3, 90, 0)")
            execSQL("INSERT INTO session_exercise (id, sessionId, exerciseId, position, targetSetsSnapshot, targetMinSnapshot, targetMaxSnapshot) VALUES (1, 1, 1, 0, 3, 6, 12)")
            execSQL("INSERT INTO set_log (id, sessionExerciseId, setIndex, value, completedAt, weight, warmup) VALUES (1, 1, 1, 8, 0, 60.0, 0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB34, 4, true, KalistDatabase.MIGRATION_3_4)
        db.query("SELECT value, weight FROM set_log WHERE id = 1").use {
            assertThat(it.moveToFirst()).isTrue()
            assertThat(it.getInt(0)).isEqualTo(8)
            assertThat(it.getDouble(1)).isEqualTo(60.0)
        }
        db.query("SELECT COUNT(*) FROM food").use { it.moveToFirst(); assertThat(it.getInt(0)).isEqualTo(0) }
        db.execSQL("INSERT INTO food (name, kcal, protein, carbs, fat, source, favorite, archived, createdAt) VALUES ('Rice', 130, 2.7, 28, 0.3, 'CUSTOM', 0, 0, 0)")
        db.execSQL("INSERT INTO food_entry (date, meal, foodId, nameSnapshot, grams, kcal, protein, carbs, fat, createdAt) VALUES (20000, 'LUNCH', 1, 'Rice', 200, 260, 5.4, 56, 0.6, 0)")
        db.query("SELECT kcal FROM food_entry").use { it.moveToFirst(); assertThat(it.getDouble(0)).isEqualTo(260.0) }
    }

    /** Opening a v1 database runs every migration in a row, up to the food tracker. */
    @Test
    fun migrate1To4() {
        helper.createDatabase(DB14, 1).apply {
            execSQL("INSERT INTO exercise (id, name, targetType, perSide, equipment, archived, createdAt) VALUES (1, 'Push-ups', 'REPS', 0, 'NONE', 0, 0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB14, 4, true, *KalistDatabase.MIGRATIONS)
        db.query("SELECT name FROM exercise").use { it.moveToFirst(); assertThat(it.getString(0)).isEqualTo("Push-ups") }
    }

    private companion object {
        const val DB34 = "migration-test-34"
        const val DB14 = "migration-test-14"
        const val DB = "migration-test"
        const val DB3 = "migration-test-3"
        const val DB13 = "migration-test-13"
    }
}
