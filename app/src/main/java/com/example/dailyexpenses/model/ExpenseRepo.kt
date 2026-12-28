package com.example.dailyexpenses.model

import com.example.dailyexpenses.Expense
import com.example.dailyexpenses.ExpenseDao
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.YearMonth

class ExpenseRepository(private val dao: ExpenseDao) {
    fun forMonth(month: YearMonth): Flow<List<Expense>> =
        dao.forMonth(month.atDay(1).toString(), month.atEndOfMonth().toString())

    fun forDay(day: LocalDate): Flow<List<Expense>> = dao.forDay(day.toString())

    suspend fun all(): List<Expense> = dao.all()
    fun monthTotals() = dao.monthTotals()
    suspend fun moveCategory(from: String, to: String) = dao.moveCategory(from, to)
    suspend fun add(e: Expense): Long = dao.insert(e)
    suspend fun update(e: Expense) = dao.update(e)
    suspend fun delete(e: Expense) = dao.delete(e)
}
