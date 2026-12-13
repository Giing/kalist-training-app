package com.kalist.training.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.kalist.training.data.db.Equipment
import com.kalist.training.data.db.Exercise
import com.kalist.training.data.db.KalistDatabase
import com.kalist.training.data.db.LoadType
import com.kalist.training.data.db.MuscleGroup
import com.kalist.training.data.db.SessionStructure
import com.kalist.training.data.db.TrainingKind
import com.kalist.training.data.repo.Seeder
import com.kalist.training.testDataStore
import com.kalist.training.R
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SeederTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, KalistDatabase::class.java).allowMainThreadQueries().build()

    @After fun tearDown() = db.close()

    @Test fun freshInstallGetsCalisthenicsGymRingsAndTemplates() = runTest {
        Seeder(context, db, testDataStore(context)).seedIfNeeded()
        val exercises = db.exerciseDao().getAll()
        assertThat(exercises.size).isEqualTo(11 + 26)
        assertThat(exercises.count { it.equipment == Equipment.RINGS }).isEqualTo(7)
        assertThat(exercises.filter { it.equipment == Equipment.BARBELL }.all { it.loadType == LoadType.EXTERNAL }).isTrue()
        // The original exercises got their muscle groups.
        assertThat(exercises.count { it.muscleGroup == MuscleGroup.OTHER }).isEqualTo(0)
        val templates = db.templateDao().getAll()
        assertThat(templates).hasSize(5)
        assertThat(templates.count { it.kind == TrainingKind.GYM && it.inRotation }).isEqualTo(2)
        assertThat(templates.single { it.structure == SessionStructure.AMRAP }.inRotation).isFalse()
    }

    /** An existing install (v1 seed done, user data present) only gains what is missing, once. */
    @Test fun upgradeKeepsUserDataAndDoesNotDuplicate() = runTest {
        val store = testDataStore(context)
        store.edit { it[booleanPreferencesKey("seeded_v1")] = true }
        val pushups = db.exerciseDao().insert(Exercise(name = context.getString(R.string.seed_pushups), description = "my note"))
        db.exerciseDao().insert(Exercise(name = "Ring dips")) // the user's own, matching the English seed name
        db.exerciseDao().insert(Exercise(name = "Dips aux anneaux")) // and the French one
        Seeder(context, db, store).seedIfNeeded()
        Seeder(context, db, store).seedIfNeeded()

        val after = db.exerciseDao().getAll()
        assertThat(after.size).isEqualTo(3 + 26 - 1)
        val restored = after.single { it.id == pushups }
        assertThat(restored.description).isEqualTo("my note")
        assertThat(restored.muscleGroup).isEqualTo(MuscleGroup.CHEST)
        // AMRAP template skips the missing seeded lunges but the gym templates are there.
        assertThat(db.templateDao().getAll()).hasSize(3)
    }
}
