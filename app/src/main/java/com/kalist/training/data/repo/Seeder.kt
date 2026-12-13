package com.kalist.training.data.repo

import android.content.Context
import android.content.res.Configuration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.room.withTransaction
import com.kalist.training.R
import com.kalist.training.data.db.Equipment
import com.kalist.training.data.db.Exercise
import com.kalist.training.data.db.KalistDatabase
import com.kalist.training.data.db.LoadType
import com.kalist.training.data.db.MuscleGroup
import com.kalist.training.data.db.SessionStructure
import com.kalist.training.data.db.TrainingKind
import com.kalist.training.data.db.TargetType
import com.kalist.training.data.db.Template
import com.kalist.training.data.db.TemplateExercise
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Inserts the spec's seed exercises and templates A and B on first launch (in the current UI language). */
@Singleton
class Seeder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: KalistDatabase,
    private val dataStore: DataStore<Preferences>,
) {
    private val mutex = Mutex()

    suspend fun seedIfNeeded() = mutex.withLock {
        val prefs = dataStore.data.first()
        if (prefs[SEEDED] != true) {
            if (db.exerciseDao().count() == 0 && db.templateDao().count() == 0) seed()
            dataStore.edit { it[SEEDED] = true }
        }
        // Added in v0.2 for existing installs too: never touches recorded data, only adds what is missing.
        if (prefs[SEEDED_GYM] != true) {
            seedGym()
            dataStore.edit { it[SEEDED_GYM] = true }
        }
    }

    /** Called after a reset: the next [seedIfNeeded] seeds again. */
    suspend fun markUnseeded() = dataStore.edit { it.remove(SEEDED); it.remove(SEEDED_GYM) }

    private fun localized(locale: Locale): Context =
        context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(locale) })

    private data class GymSpec(
        val key: String, val name: Int, val equipment: Equipment, val load: LoadType, val group: MuscleGroup,
        val type: TargetType = TargetType.REPS, val perSide: Boolean = false, val easier: Int? = null, val harder: Int? = null,
    )

    /**
     * Gym and rings exercises, muscle groups for the original exercises, and the gym and AMRAP
     * templates. Names are matched in French and English so nothing is duplicated.
     */
    private suspend fun seedGym() = db.withTransaction {
        val fr = localized(Locale.FRENCH)
        val en = localized(Locale.ENGLISH)
        fun s(id: Int): String = context.getString(id)
        fun names(id: Int): Set<String> = setOf(fr.getString(id), en.getString(id), context.getString(id)).map { it.trim().lowercase() }.toSet()
        val exerciseDao = db.exerciseDao()
        val existing = exerciseDao.getAll()
        fun find(id: Int) = names(id).let { n -> existing.firstOrNull { it.name.trim().lowercase() in n } }

        // Muscle groups of the original exercises (only when still unset).
        listOf(
            R.string.seed_pushups to MuscleGroup.CHEST, R.string.seed_rows to MuscleGroup.BACK, R.string.seed_dips to MuscleGroup.ARMS,
            R.string.seed_lunges to MuscleGroup.LEGS, R.string.seed_plank to MuscleGroup.CORE, R.string.seed_pullups to MuscleGroup.BACK,
            R.string.seed_pike to MuscleGroup.SHOULDERS, R.string.seed_diamond to MuscleGroup.ARMS, R.string.seed_bulgarian to MuscleGroup.LEGS,
            R.string.seed_hollow to MuscleGroup.CORE, R.string.seed_side_plank to MuscleGroup.CORE,
        ).forEach { (id, group) ->
            find(id)?.takeIf { it.muscleGroup == MuscleGroup.OTHER }?.let { exerciseDao.update(it.copy(muscleGroup = group)) }
        }

        val b = Equipment.BARBELL; val d = Equipment.DUMBBELL; val c = Equipment.CABLE; val m = Equipment.MACHINE; val r = Equipment.RINGS
        val x = LoadType.EXTERNAL; val bw = LoadType.BODYWEIGHT
        val specs = listOf(
            GymSpec("bench", R.string.seed_bench, b, x, MuscleGroup.CHEST),
            GymSpec("squat", R.string.seed_squat, b, x, MuscleGroup.LEGS),
            GymSpec("deadlift", R.string.seed_deadlift, b, x, MuscleGroup.BACK),
            GymSpec("ohp", R.string.seed_ohp, b, x, MuscleGroup.SHOULDERS),
            GymSpec("row", R.string.seed_barbell_row, b, x, MuscleGroup.BACK),
            GymSpec("rdl", R.string.seed_rdl, b, x, MuscleGroup.LEGS),
            GymSpec("hip", R.string.seed_hip_thrust, b, x, MuscleGroup.LEGS),
            GymSpec("incline", R.string.seed_incline_db, d, x, MuscleGroup.CHEST),
            GymSpec("pulldown", R.string.seed_lat_pulldown, c, x, MuscleGroup.BACK),
            GymSpec("cablerow", R.string.seed_cable_row, c, x, MuscleGroup.BACK),
            GymSpec("legpress", R.string.seed_leg_press, m, x, MuscleGroup.LEGS),
            GymSpec("legcurl", R.string.seed_leg_curl, m, x, MuscleGroup.LEGS),
            GymSpec("curl", R.string.seed_db_curl, d, x, MuscleGroup.ARMS),
            GymSpec("pushdown", R.string.seed_triceps_pushdown, c, x, MuscleGroup.ARMS),
            GymSpec("lateral", R.string.seed_lateral_raise, d, x, MuscleGroup.SHOULDERS),
            GymSpec("facepull", R.string.seed_face_pull, c, x, MuscleGroup.SHOULDERS),
            GymSpec("dblunges", R.string.seed_db_lunges, d, x, MuscleGroup.LEGS, perSide = true),
            GymSpec("swing", R.string.seed_kb_swing, Equipment.KETTLEBELL, x, MuscleGroup.FULL_BODY),
            GymSpec("goblet", R.string.seed_goblet_squat, Equipment.KETTLEBELL, x, MuscleGroup.LEGS),
            GymSpec("ringdips", R.string.seed_ring_dips, r, bw, MuscleGroup.CHEST, easier = R.string.seed_ring_dips_easier, harder = R.string.seed_ring_dips_harder),
            GymSpec("ringrows", R.string.seed_ring_rows, r, bw, MuscleGroup.BACK, easier = R.string.seed_ring_rows_easier, harder = R.string.seed_ring_rows_harder),
            GymSpec("ringpushups", R.string.seed_ring_pushups, r, bw, MuscleGroup.CHEST, easier = R.string.seed_ring_pushups_easier, harder = R.string.seed_ring_pushups_harder),
            GymSpec("ringsupport", R.string.seed_ring_support, r, bw, MuscleGroup.SHOULDERS, TargetType.TIME, easier = R.string.seed_ring_support_easier, harder = R.string.seed_ring_support_harder),
            GymSpec("ringpullups", R.string.seed_ring_pullups, r, bw, MuscleGroup.BACK, easier = R.string.seed_ring_pullups_easier, harder = R.string.seed_ring_pullups_harder),
            GymSpec("muscleup", R.string.seed_ring_muscle_up, r, bw, MuscleGroup.FULL_BODY, easier = R.string.seed_ring_muscle_up_easier, harder = R.string.seed_ring_muscle_up_harder),
            GymSpec("fallout", R.string.seed_ring_fallout, r, bw, MuscleGroup.CORE, easier = R.string.seed_ring_fallout_easier, harder = R.string.seed_ring_fallout_harder),
        )
        val now = Instant.now()
        val ids = specs.associate { spec ->
            spec.key to (find(spec.name)?.id ?: exerciseDao.insert(
                Exercise(
                    name = s(spec.name), targetType = spec.type, perSide = spec.perSide, equipment = spec.equipment,
                    easierVariant = spec.easier?.let(::s), harderVariant = spec.harder?.let(::s), createdAt = now,
                    loadType = spec.load, muscleGroup = spec.group,
                )
            ))
        }
        val lunges = find(R.string.seed_lunges)?.id

        val templateDao = db.templateDao()
        val templates = templateDao.getAll()
        fun hasTemplate(id: Int) = names(id).let { n -> templates.any { it.name.trim().lowercase() in n } }
        fun item(key: String, sets: Int, min: Int, max: Int, superset: Boolean = false) = TemplateExercise(
            templateId = 0, exerciseId = ids.getValue(key), position = 0, targetSets = sets, targetMin = min, targetMax = max,
            supersetWithNext = superset,
        )
        if (!hasTemplate(R.string.seed_template_gym_a)) templateDao.save(
            Template(name = s(R.string.seed_template_gym_a), colorArgb = 0xFF4F5BD5.toInt(), rounds = 3, restSeconds = 120, createdAt = now,
                kind = TrainingKind.GYM, structure = SessionStructure.SETS),
            listOf(item("squat", 3, 5, 8), item("bench", 3, 6, 10), item("row", 3, 8, 10), item("lateral", 3, 12, 15, superset = true), item("facepull", 3, 12, 15)),
        )
        if (!hasTemplate(R.string.seed_template_gym_b)) templateDao.save(
            Template(name = s(R.string.seed_template_gym_b), colorArgb = 0xFF8E44AD.toInt(), rounds = 3, restSeconds = 120, createdAt = now.plusMillis(1),
                kind = TrainingKind.GYM, structure = SessionStructure.SETS),
            listOf(item("deadlift", 3, 3, 5), item("ohp", 3, 6, 10), item("pulldown", 3, 8, 12), item("legpress", 3, 10, 12),
                item("curl", 3, 10, 12, superset = true), item("pushdown", 3, 10, 12)),
        )
        if (!hasTemplate(R.string.seed_template_amrap)) templateDao.save(
            Template(name = s(R.string.seed_template_amrap), colorArgb = 0xFFF2A007.toInt(), rounds = 1, restSeconds = 0, createdAt = now.plusMillis(2),
                inRotation = false, structure = SessionStructure.AMRAP, amrapMinutes = 12),
            listOfNotNull(
                item("ringrows", 1, 8, 8), item("ringpushups", 1, 8, 8),
                lunges?.let { TemplateExercise(templateId = 0, exerciseId = it, position = 0, targetSets = 1, targetMin = 10, targetMax = 10) },
            ),
        )
    }

    private suspend fun seed() = db.withTransaction {
        fun s(id: Int): String = context.getString(id)
        val now = Instant.now()
        fun ex(name: Int, type: TargetType, perSide: Boolean, eq: Equipment, easier: Int, harder: Int) =
            Exercise(name = s(name), targetType = type, perSide = perSide, equipment = eq,
                easierVariant = s(easier), harderVariant = s(harder), createdAt = now)

        val exercises = listOf(
            ex(R.string.seed_pushups, TargetType.REPS, false, Equipment.NONE, R.string.seed_pushups_easier, R.string.seed_pushups_harder),
            ex(R.string.seed_rows, TargetType.REPS, false, Equipment.TABLE, R.string.seed_rows_easier, R.string.seed_rows_harder),
            ex(R.string.seed_dips, TargetType.REPS, false, Equipment.CHAIR_BENCH, R.string.seed_dips_easier, R.string.seed_dips_harder),
            ex(R.string.seed_lunges, TargetType.REPS, true, Equipment.NONE, R.string.seed_lunges_easier, R.string.seed_lunges_harder),
            ex(R.string.seed_plank, TargetType.TIME, false, Equipment.NONE, R.string.seed_plank_easier, R.string.seed_plank_harder),
            ex(R.string.seed_pullups, TargetType.REPS, false, Equipment.BAR, R.string.seed_pullups_easier, R.string.seed_pullups_harder),
            ex(R.string.seed_pike, TargetType.REPS, false, Equipment.NONE, R.string.seed_pike_easier, R.string.seed_pike_harder),
            ex(R.string.seed_diamond, TargetType.REPS, false, Equipment.NONE, R.string.seed_diamond_easier, R.string.seed_diamond_harder),
            ex(R.string.seed_bulgarian, TargetType.REPS, true, Equipment.CHAIR_BENCH, R.string.seed_bulgarian_easier, R.string.seed_bulgarian_harder),
            ex(R.string.seed_hollow, TargetType.TIME, false, Equipment.NONE, R.string.seed_hollow_easier, R.string.seed_hollow_harder),
            ex(R.string.seed_side_plank, TargetType.TIME, true, Equipment.NONE, R.string.seed_side_plank_easier, R.string.seed_side_plank_harder),
        )
        val ids = db.exerciseDao().insertAll(exercises)
        val (pushups, rows, dips, lunges, plank) = ids.subList(0, 5)
        val (pullups, pike, diamond, bulgarian, hollow) = ids.subList(5, 10)
        val sidePlank = ids[10]

        fun item(exerciseId: Long, min: Int, max: Int, note: String? = null) =
            TemplateExercise(templateId = 0, exerciseId = exerciseId, position = 0, targetSets = 3, targetMin = min, targetMax = max, note = note)

        val templateDao = db.templateDao()
        templateDao.save(
            Template(name = s(R.string.seed_template_a), colorArgb = 0xFFE8572A.toInt(), rounds = 3, restSeconds = 90, createdAt = now),
            listOf(item(pushups, 6, 12), item(rows, 6, 10), item(dips, 8, 12), item(lunges, 8, 8), item(plank, 30, 45)),
        )
        templateDao.save(
            Template(name = s(R.string.seed_template_b), colorArgb = 0xFF1F7A8C.toInt(), rounds = 3, restSeconds = 90, createdAt = now.plusMillis(1)),
            listOf(
                item(pullups, 1, 10, s(R.string.seed_pullups_note)),
                item(pike, 6, 10), item(diamond, 6, 10), item(bulgarian, 8, 8), item(hollow, 20, 30), item(sidePlank, 20, 30),
            ),
        )
    }

    private companion object {
        val SEEDED = booleanPreferencesKey("seeded_v1")
        val SEEDED_GYM = booleanPreferencesKey("seeded_gym_v2")
    }
}
