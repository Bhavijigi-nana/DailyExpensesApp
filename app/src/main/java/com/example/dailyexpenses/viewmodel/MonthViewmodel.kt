package com.example.dailyexpenses.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailyexpenses.AppDb
import com.example.dailyexpenses.CATEGORIES
import com.example.dailyexpenses.Expense
import com.example.dailyexpenses.buildGrid
import com.example.dailyexpenses.model.ExpenseRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.YearMonth

data class MonthUiState(
    val month: YearMonth = YearMonth.now(),
    val expenses: List<Expense> = emptyList(),
    val grid: Map<String, Map<String, Double>> = emptyMap(),
    val remarks: Map<String, String> = emptyMap(),
    val categoryTotals: Map<String, Double> = emptyMap(),
    val grandTotal: Double = 0.0,
    val selectedDate: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class MonthViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = ExpenseRepository(AppDb.get(app).dao())

    private val month = MutableStateFlow(YearMonth.now())
    private val selected = MutableStateFlow<String?>(null)

    val state: StateFlow<MonthUiState> = combine(
        month.flatMapLatest { m -> repo.forMonth(m).map { list -> m to list } },
        selected
    ) { (m, list), sel ->
        val grid = buildGrid(list)
        MonthUiState(
            month = m,
            expenses = list,
            grid = grid,
            remarks = list.filter { it.remark.isNotBlank() }
                .groupBy({ it.date }, { it.remark })
                .mapValues { it.value.joinToString(", ") },
            categoryTotals = CATEGORIES.associateWith { c -> grid.values.sumOf { it[c] ?: 0.0 } },
            grandTotal = list.sumOf { it.amount },
            selectedDate = sel
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MonthUiState())

    fun prevMonth() = month.update { it.minusMonths(1) }
    fun nextMonth() = month.update { it.plusMonths(1) }
    fun selectDate(d: String?) { selected.value = d }
    fun delete(e: Expense) = viewModelScope.launch { repo.delete(e) }
}