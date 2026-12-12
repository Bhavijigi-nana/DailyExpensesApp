package com.example.dailyexpenses

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "expenses")
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,      // "2026-11-04" (ISO, so range queries sort correctly)
    val category: String,  // "Outside Food"
    val amount: Double,
    val remark: String = ""
)

@Dao
interface ExpenseDao {
    @Insert suspend fun insert(e: Expense): Long
    @Update suspend fun update(e: Expense)
    @Delete suspend fun delete(e: Expense)

    @Query("SELECT * FROM expenses WHERE date BETWEEN :start AND :end ORDER BY date, id")
    fun forMonth(start: String, end: String): Flow<List<Expense>>

    @Query("SELECT * FROM expenses WHERE date = :date ORDER BY id DESC")
    fun forDay(date: String): Flow<List<Expense>>

    @Query("SELECT * FROM expenses ORDER BY date, id")
    suspend fun all(): List<Expense>
}

@Database(entities = [Expense::class], version = 1)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): ExpenseDao

    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(ctx: Context): AppDb = inst ?: synchronized(this) {
            Room.databaseBuilder(ctx.applicationContext, AppDb::class.java, "expenses.db")
                .build().also { inst = it }
        }
    }
}

val CATEGORIES = listOf(
    "Grocery", "Sabji", "Chicken/Fish", "Cosmetics", "Fruits", "Juices/Drink",
    "Phone", "Petrol", "Outside Food", "Others", "Power", "School"
)

// Turns a month's expenses into your grid: date -> (category -> sum)
fun buildGrid(list: List<Expense>): Map<String, Map<String, Double>> =
    list.groupBy { it.date }.mapValues { (_, day) ->
        day.groupBy { it.category }.mapValues { (_, items) -> items.sumOf { it.amount } }
    }