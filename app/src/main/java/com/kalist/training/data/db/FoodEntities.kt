package com.kalist.training.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate

/** Where a food comes from. Stored by name. */
enum class FoodSource { CUSTOM, OPEN_FOOD_FACTS }

/** Stored by name: new values can be added at the end without a migration. */
enum class Meal { BREAKFAST, LUNCH, DINNER, SNACK }

/**
 * A food with its nutrition facts per 100 g (or 100 ml). Foods found on Open Food Facts are saved
 * locally on first use, so they work offline afterwards. Schema v4.
 */
@Entity(tableName = "food", indices = [Index(value = ["barcode"], unique = true), Index("name")])
data class Food(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val brand: String? = null,
    val barcode: String? = null,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val fiber: Double? = null,
    val sugars: Double? = null,
    val salt: Double? = null,
    /** Size of one serving in grams, when known ("1 bar = 45 g"). */
    val servingGrams: Double? = null,
    val servingLabel: String? = null,
    val source: FoodSource = FoodSource.CUSTOM,
    val favorite: Boolean = false,
    /** Hidden from lists; diary entries keep working. */
    val archived: Boolean = false,
    val createdAt: Instant = Instant.now(),
)

/**
 * One line of the food diary. Nutrition totals are stored with the entry so that editing or
 * deleting a food never rewrites past days. [foodId] is null for a quick add (calories and macros
 * typed directly) or when the food was deleted.
 */
@Entity(
    tableName = "food_entry",
    foreignKeys = [ForeignKey(entity = Food::class, parentColumns = ["id"], childColumns = ["foodId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("date"), Index("foodId")],
)
data class FoodEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val meal: Meal,
    val foodId: Long?,
    val nameSnapshot: String,
    val brandSnapshot: String? = null,
    /** 0 for a quick add. */
    val grams: Double,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val createdAt: Instant = Instant.now(),
)

/** Totals of one day of the diary. */
data class DayNutrition(
    val date: LocalDate,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val entries: Int,
)
