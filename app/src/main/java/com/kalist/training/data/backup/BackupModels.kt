package com.kalist.training.data.backup

import com.kalist.training.data.db.Equipment
import com.kalist.training.data.db.Exercise
import com.kalist.training.data.db.Food
import com.kalist.training.data.db.FoodEntry
import com.kalist.training.data.db.FoodSource
import com.kalist.training.data.db.Meal
import com.kalist.training.data.db.LoadType
import com.kalist.training.data.db.MuscleGroup
import com.kalist.training.data.db.SessionStructure
import com.kalist.training.data.db.TrainingKind
import com.kalist.training.data.db.Session
import com.kalist.training.data.db.SessionExercise
import com.kalist.training.data.db.SessionStatus
import com.kalist.training.data.db.SetLog
import com.kalist.training.data.db.TargetType
import com.kalist.training.data.db.Template
import com.kalist.training.data.db.TemplateExercise
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate

/**
 * JSON backup format. Instants are epoch milliseconds, dates are ISO-8601 strings. Bump [VERSION]
 * and keep reading older versions when the format changes.
 */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val exportedAt: Long,
    val exercises: List<ExerciseDto>,
    val templates: List<TemplateDto>,
    val templateExercises: List<TemplateExerciseDto>,
    val sessions: List<SessionDto>,
    val sessionExercises: List<SessionExerciseDto>,
    val setLogs: List<SetLogDto>,
    /** Version 3. */
    val foods: List<FoodDto> = emptyList(),
    val foodEntries: List<FoodEntryDto> = emptyList(),
) {
    companion object {
        const val FORMAT = "kalist-backup"
        const val VERSION = 3
    }
}

@Serializable
data class ExerciseDto(
    val id: Long, val name: String, val description: String? = null, val targetType: String,
    val perSide: Boolean, val easierVariant: String? = null, val harderVariant: String? = null,
    val equipment: String, val archived: Boolean, val createdAt: Long,
    val loadType: String = "BODYWEIGHT", val muscleGroup: String = "OTHER",
)

@Serializable
data class TemplateDto(
    val id: Long, val name: String, val description: String? = null, val colorArgb: Int,
    val rounds: Int, val restSeconds: Int, val inRotation: Boolean = true, val createdAt: Long,
    val kind: String = "CALISTHENICS", val structure: String = "CIRCUIT", val amrapMinutes: Int = 12,
)

@Serializable
data class TemplateExerciseDto(
    val id: Long, val templateId: Long, val exerciseId: Long, val position: Int,
    val targetSets: Int, val targetMin: Int, val targetMax: Int, val note: String? = null,
    val targetWeight: Double? = null, val lastSetAmrap: Boolean = false, val supersetWithNext: Boolean = false,
)

@Serializable
data class SessionDto(
    val id: Long, val templateId: Long? = null, val templateNameSnapshot: String, val templateColorSnapshot: Int,
    val date: String, val status: String, val startedAt: Long? = null, val finishedAt: Long? = null,
    val rpe: Int? = null, val notes: String? = null, val roundsSnapshot: Int = 3, val restSecondsSnapshot: Int = 90,
    val cursorStep: Int = 0,
    val kindSnapshot: String = "CALISTHENICS", val structureSnapshot: String = "CIRCUIT", val amrapSecondsSnapshot: Int = 0,
    val deload: Boolean = false,
)

@Serializable
data class SessionExerciseDto(
    val id: Long, val sessionId: Long, val exerciseId: Long, val position: Int, val variant: String? = null,
    val targetSetsSnapshot: Int, val targetMinSnapshot: Int, val targetMaxSnapshot: Int,
    val noteSnapshot: String? = null, val skipped: Boolean = false,
    val targetWeightSnapshot: Double? = null, val lastSetAmrapSnapshot: Boolean = false, val supersetWithNextSnapshot: Boolean = false,
)

@Serializable
data class SetLogDto(
    val id: Long, val sessionExerciseId: Long, val setIndex: Int, val value: Int, val completedAt: Long,
    val weight: Double? = null, val warmup: Boolean = false,
)

@Serializable
data class FoodDto(
    val id: Long, val name: String, val brand: String? = null, val barcode: String? = null,
    val kcal: Double, val protein: Double, val carbs: Double, val fat: Double,
    val fiber: Double? = null, val sugars: Double? = null, val salt: Double? = null,
    val servingGrams: Double? = null, val servingLabel: String? = null,
    val source: String = "CUSTOM", val favorite: Boolean = false, val archived: Boolean = false, val createdAt: Long,
)

@Serializable
data class FoodEntryDto(
    val id: Long, val date: String, val meal: String, val foodId: Long? = null,
    val name: String, val brand: String? = null, val grams: Double,
    val kcal: Double, val protein: Double, val carbs: Double, val fat: Double, val createdAt: Long,
)

private inline fun <reified E : Enum<E>> String.toEnumOr(default: E): E = enumValues<E>().firstOrNull { it.name == this } ?: default

fun Exercise.toDto() = ExerciseDto(id, name, description, targetType.name, perSide, easierVariant, harderVariant, equipment.name, archived,
    createdAt.toEpochMilli(), loadType.name, muscleGroup.name)
fun ExerciseDto.toEntity() = Exercise(id, name, description, targetType.toEnumOr(TargetType.REPS), perSide, easierVariant, harderVariant,
    equipment.toEnumOr(Equipment.NONE), archived, Instant.ofEpochMilli(createdAt), loadType.toEnumOr(LoadType.BODYWEIGHT), muscleGroup.toEnumOr(MuscleGroup.OTHER))

fun Template.toDto() = TemplateDto(id, name, description, colorArgb, rounds, restSeconds, inRotation, createdAt.toEpochMilli(), kind.name, structure.name, amrapMinutes)
fun TemplateDto.toEntity() = Template(id, name, description, colorArgb, rounds, restSeconds, inRotation, Instant.ofEpochMilli(createdAt),
    kind.toEnumOr(TrainingKind.CALISTHENICS), structure.toEnumOr(SessionStructure.CIRCUIT), amrapMinutes)

fun TemplateExercise.toDto() = TemplateExerciseDto(id, templateId, exerciseId, position, targetSets, targetMin, targetMax, note, targetWeight, lastSetAmrap, supersetWithNext)
fun TemplateExerciseDto.toEntity() = TemplateExercise(id, templateId, exerciseId, position, targetSets, targetMin, targetMax, note, targetWeight, lastSetAmrap, supersetWithNext)

fun Session.toDto() = SessionDto(id, templateId, templateNameSnapshot, templateColorSnapshot, date.toString(), status.name,
    startedAt?.toEpochMilli(), finishedAt?.toEpochMilli(), rpe, notes, roundsSnapshot, restSecondsSnapshot, cursorStep,
    kindSnapshot.name, structureSnapshot.name, amrapSecondsSnapshot, deload)
fun SessionDto.toEntity() = Session(id, templateId, templateNameSnapshot, templateColorSnapshot, LocalDate.parse(date),
    status.toEnumOr(SessionStatus.COMPLETED), startedAt?.let(Instant::ofEpochMilli), finishedAt?.let(Instant::ofEpochMilli),
    rpe, notes, roundsSnapshot, restSecondsSnapshot, cursorStep, restEndsAt = null,
    kindSnapshot = kindSnapshot.toEnumOr(TrainingKind.CALISTHENICS), structureSnapshot = structureSnapshot.toEnumOr(SessionStructure.CIRCUIT),
    amrapSecondsSnapshot = amrapSecondsSnapshot, timerEndsAt = null, deload = deload)

fun SessionExercise.toDto() = SessionExerciseDto(id, sessionId, exerciseId, position, variant, targetSetsSnapshot, targetMinSnapshot, targetMaxSnapshot,
    noteSnapshot, skipped, targetWeightSnapshot, lastSetAmrapSnapshot, supersetWithNextSnapshot)
fun SessionExerciseDto.toEntity() = SessionExercise(id, sessionId, exerciseId, position, variant, targetSetsSnapshot, targetMinSnapshot, targetMaxSnapshot,
    noteSnapshot, skipped, targetWeightSnapshot, lastSetAmrapSnapshot, supersetWithNextSnapshot)

fun SetLog.toDto() = SetLogDto(id, sessionExerciseId, setIndex, value, completedAt.toEpochMilli(), weight, warmup)
fun SetLogDto.toEntity() = SetLog(id, sessionExerciseId, setIndex, value, Instant.ofEpochMilli(completedAt), weight, warmup)

fun Food.toDto() = FoodDto(id, name, brand, barcode, kcal, protein, carbs, fat, fiber, sugars, salt, servingGrams, servingLabel,
    source.name, favorite, archived, createdAt.toEpochMilli())
fun FoodDto.toEntity() = Food(id, name, brand, barcode, kcal, protein, carbs, fat, fiber, sugars, salt, servingGrams, servingLabel,
    source.toEnumOr(FoodSource.CUSTOM), favorite, archived, Instant.ofEpochMilli(createdAt))

fun FoodEntry.toDto() = FoodEntryDto(id, date.toString(), meal.name, foodId, nameSnapshot, brandSnapshot, grams, kcal, protein, carbs, fat, createdAt.toEpochMilli())
fun FoodEntryDto.toEntity() = FoodEntry(id, LocalDate.parse(date), meal.toEnumOr(Meal.SNACK), foodId, name, brand, grams, kcal, protein, carbs, fat,
    Instant.ofEpochMilli(createdAt))
