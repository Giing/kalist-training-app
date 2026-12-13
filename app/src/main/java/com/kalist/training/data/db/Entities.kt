package com.kalist.training.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate

enum class TargetType { REPS, TIME }

/** Stored by name: new values can be added at the end without a migration. */
enum class Equipment { NONE, BAR, TABLE, CHAIR_BENCH, BAND, RINGS, BARBELL, DUMBBELL, KETTLEBELL, MACHINE, CABLE }

/**
 * [BODYWEIGHT]: the weight of a set is optional extra load (vest, belt, dumbbell between the feet).
 * [EXTERNAL]: the weight of a set is the load lifted (barbell, dumbbells, machine).
 */
enum class LoadType { BODYWEIGHT, EXTERNAL }

enum class MuscleGroup { CHEST, BACK, SHOULDERS, ARMS, LEGS, CORE, FULL_BODY, OTHER }

/** Which A/B rotation a template belongs to. */
enum class TrainingKind { CALISTHENICS, GYM }

/**
 * [CIRCUIT]: round 1 through every exercise, then round 2... (rest between rounds).
 * [SETS]: all sets of an exercise (or a superset) before the next one (rest between sets).
 * [AMRAP]: as many rounds as possible of the circuit within a time cap.
 */
enum class SessionStructure { CIRCUIT, SETS, AMRAP }

enum class SessionStatus { PLANNED, IN_PROGRESS, COMPLETED, SKIPPED }

@Entity(tableName = "exercise")
data class Exercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String? = null,
    val targetType: TargetType = TargetType.REPS,
    val perSide: Boolean = false,
    val easierVariant: String? = null,
    val harderVariant: String? = null,
    val equipment: Equipment = Equipment.NONE,
    val archived: Boolean = false,
    val createdAt: Instant = Instant.now(),
    /** Schema v3. */
    @ColumnInfo(defaultValue = "BODYWEIGHT") val loadType: LoadType = LoadType.BODYWEIGHT,
    /** Schema v3. */
    @ColumnInfo(defaultValue = "OTHER") val muscleGroup: MuscleGroup = MuscleGroup.OTHER,
)

@Entity(tableName = "template")
data class Template(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String? = null,
    val colorArgb: Int,
    val rounds: Int = 3,
    val restSeconds: Int = 90,
    /** Part of the A/B alternation used to suggest the next template. */
    @ColumnInfo(defaultValue = "1") val inRotation: Boolean = true,
    val createdAt: Instant = Instant.now(),
    /** Schema v3: each kind has its own rotation. */
    @ColumnInfo(defaultValue = "CALISTHENICS") val kind: TrainingKind = TrainingKind.CALISTHENICS,
    /** Schema v3. */
    @ColumnInfo(defaultValue = "CIRCUIT") val structure: SessionStructure = SessionStructure.CIRCUIT,
    /** Schema v3: time cap of an AMRAP template. */
    @ColumnInfo(defaultValue = "12") val amrapMinutes: Int = 12,
)

@Entity(
    tableName = "template_exercise",
    foreignKeys = [
        ForeignKey(entity = Template::class, parentColumns = ["id"], childColumns = ["templateId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Exercise::class, parentColumns = ["id"], childColumns = ["exerciseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("templateId"), Index("exerciseId")],
)
data class TemplateExercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val templateId: Long,
    val exerciseId: Long,
    val position: Int,
    val targetSets: Int,
    /** Reps or seconds depending on [Exercise.targetType]. */
    val targetMin: Int,
    val targetMax: Int,
    val note: String? = null,
    /** Schema v3: kg (load, or extra load for bodyweight exercises). */
    val targetWeight: Double? = null,
    /** Schema v3: the last set is "as many reps as possible". */
    @ColumnInfo(defaultValue = "0") val lastSetAmrap: Boolean = false,
    /** Schema v3: alternated with the next exercise (SETS structure). */
    @ColumnInfo(defaultValue = "0") val supersetWithNext: Boolean = false,
)

@Entity(
    tableName = "session",
    foreignKeys = [
        ForeignKey(entity = Template::class, parentColumns = ["id"], childColumns = ["templateId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("templateId"), Index("date"), Index("status")],
)
data class Session(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val templateId: Long?,
    /** History survives template edits and deletes. */
    val templateNameSnapshot: String,
    val templateColorSnapshot: Int,
    val date: LocalDate,
    val status: SessionStatus,
    val startedAt: Instant? = null,
    val finishedAt: Instant? = null,
    val rpe: Int? = null,
    val notes: String? = null,
    val roundsSnapshot: Int = 3,
    val restSecondsSnapshot: Int = 90,
    /** Index of the current step, persisted so a killed session resumes in place. */
    val cursorStep: Int = 0,
    /** When the rest timer running at the time of the last save ends, if any. */
    val restEndsAt: Instant? = null,
    /** Schema v3. */
    @ColumnInfo(defaultValue = "CALISTHENICS") val kindSnapshot: TrainingKind = TrainingKind.CALISTHENICS,
    /** Schema v3. */
    @ColumnInfo(defaultValue = "CIRCUIT") val structureSnapshot: SessionStructure = SessionStructure.CIRCUIT,
    /** Schema v3: AMRAP time cap. */
    @ColumnInfo(defaultValue = "0") val amrapSecondsSnapshot: Int = 0,
    /** Schema v3: end of the AMRAP clock once started. */
    val timerEndsAt: Instant? = null,
    /** Schema v3: run during a deload week (fewer sets, lighter loads). */
    @ColumnInfo(defaultValue = "0") val deload: Boolean = false,
)

@Entity(
    tableName = "session_exercise",
    foreignKeys = [
        ForeignKey(entity = Session::class, parentColumns = ["id"], childColumns = ["sessionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Exercise::class, parentColumns = ["id"], childColumns = ["exerciseId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("sessionId"), Index("exerciseId")],
)
data class SessionExercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exerciseId: Long,
    val position: Int,
    val variant: String? = null,
    val targetSetsSnapshot: Int,
    val targetMinSnapshot: Int,
    val targetMaxSnapshot: Int,
    val noteSnapshot: String? = null,
    /** Skipped for the rest of the session (schema v2). */
    @ColumnInfo(defaultValue = "0") val skipped: Boolean = false,
    /** Schema v3. */
    val targetWeightSnapshot: Double? = null,
    /** Schema v3. */
    @ColumnInfo(defaultValue = "0") val lastSetAmrapSnapshot: Boolean = false,
    /** Schema v3. */
    @ColumnInfo(defaultValue = "0") val supersetWithNextSnapshot: Boolean = false,
)

@Entity(
    tableName = "set_log",
    foreignKeys = [
        ForeignKey(entity = SessionExercise::class, parentColumns = ["id"], childColumns = ["sessionExerciseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["sessionExerciseId", "warmup", "setIndex"], unique = true)],
)
data class SetLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionExerciseId: Long,
    /** 1-based, numbered separately for warm-up and work sets. */
    val setIndex: Int,
    /** Reps or seconds. */
    val value: Int,
    val completedAt: Instant = Instant.now(),
    /** Schema v3: kg lifted (EXTERNAL) or extra kg (BODYWEIGHT); null = none. */
    val weight: Double? = null,
    /** Schema v3: warm-up sets never count in stats, records or volume. */
    @ColumnInfo(defaultValue = "0") val warmup: Boolean = false,
)
