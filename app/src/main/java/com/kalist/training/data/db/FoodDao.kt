package com.kalist.training.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface FoodDao {
    @Insert suspend fun insert(food: Food): Long
    @Insert suspend fun insertAll(foods: List<Food>): List<Long>
    @Update suspend fun update(food: Food)

    @Query("DELETE FROM food WHERE id = :id") suspend fun delete(id: Long)

    @Query("SELECT * FROM food WHERE id = :id") suspend fun get(id: Long): Food?
    @Query("SELECT * FROM food WHERE id = :id") fun observe(id: Long): Flow<Food?>
    @Query("SELECT * FROM food WHERE barcode = :barcode LIMIT 1") suspend fun byBarcode(barcode: String): Food?
    @Query("SELECT * FROM food") suspend fun getAll(): List<Food>

    /** Local foods matching [query] (name or brand), favorites first. */
    @Query(
        """SELECT * FROM food WHERE archived = 0 AND (name LIKE '%' || :query || '%' OR brand LIKE '%' || :query || '%')
           ORDER BY favorite DESC, name COLLATE NOCASE LIMIT 50""",
    )
    fun search(query: String): Flow<List<Food>>

    /** Foods used most recently first, then favorites and custom foods never logged. */
    @Query(
        """SELECT food.* FROM food LEFT JOIN (
               SELECT foodId, MAX(createdAt) AS lastUsed FROM food_entry WHERE foodId IS NOT NULL GROUP BY foodId
           ) used ON used.foodId = food.id
           WHERE food.archived = 0 AND (used.lastUsed IS NOT NULL OR food.favorite = 1 OR food.source = 'CUSTOM')
           ORDER BY food.favorite DESC, used.lastUsed DESC, food.name COLLATE NOCASE LIMIT :limit""",
    )
    fun recent(limit: Int = 30): Flow<List<Food>>

    @Insert suspend fun insertEntry(entry: FoodEntry): Long
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertEntries(entries: List<FoodEntry>): List<Long>
    @Update suspend fun updateEntry(entry: FoodEntry)
    @Query("DELETE FROM food_entry WHERE id = :id") suspend fun deleteEntry(id: Long)
    @Query("SELECT * FROM food_entry WHERE id = :id") suspend fun getEntry(id: Long): FoodEntry?
    @Query("SELECT * FROM food_entry") suspend fun getAllEntries(): List<FoodEntry>

    @Query("SELECT * FROM food_entry WHERE date = :date AND meal = :meal ORDER BY createdAt, id")
    suspend fun entriesOf(date: LocalDate, meal: Meal): List<FoodEntry>

    @Query("SELECT * FROM food_entry WHERE date = :date ORDER BY createdAt, id")
    fun observeDay(date: LocalDate): Flow<List<FoodEntry>>

    @Query(
        """SELECT date, SUM(kcal) AS kcal, SUM(protein) AS protein, SUM(carbs) AS carbs, SUM(fat) AS fat, COUNT(*) AS entries
           FROM food_entry GROUP BY date ORDER BY date""",
    )
    fun observeDailyTotals(): Flow<List<DayNutrition>>

    /** The last grams logged for a food, to prefill the next entry. */
    @Query("SELECT grams FROM food_entry WHERE foodId = :foodId AND grams > 0 ORDER BY createdAt DESC LIMIT 1")
    suspend fun lastGrams(foodId: Long): Double?
}
