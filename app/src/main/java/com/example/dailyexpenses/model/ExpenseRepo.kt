package com.example.dailyexpenses.model

import com.example.dailyexpenses.Expense
import com.example.dailyexpenses.ExpenseDao
import kotlinx.coroutines.flow.Flow
import java.time.YearMonth

class ExpenseRepository(private val dao: ExpenseDao) {
    fun forMonth(month: YearMonth): Flow<List<Expense>> =
        dao.forMonth(month.atDay(1).toString(), month.atEndOfMonth().toString())

    suspend fun add(e: Expense) = dao.insert(e)
    suspend fun delete(e: Expense) = dao.delete(e)
}