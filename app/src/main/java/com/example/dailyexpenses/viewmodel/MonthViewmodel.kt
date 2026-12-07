package com.example.dailyexpenses.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailyexpenses.*
import com.example.dailyexpenses.model.ExpenseRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

data class DayGroup(val date: LocalDate, val total: Double, val items: List<Expense>)

data class MonthUiState(
    val month: YearMonth = YearMonth.now(),
    val expenses: List<Expense> = emptyList(),
    val grid: Map<String, Map<String, Double>> = emptyMap(),
    val remarks: Map<String, String> = emptyMap(),
    val categoryTotals: Map<String, Double> = emptyMap(),
    val grandTotal: Double = 0.0,
    val days: List<DayGroup> = emptyList(),           // newest day first, only days with spending
    val byCategory: List<Pair<String, Double>> = emptyList(), // biggest first
    val dailyAverage: Double = 0.0,
    val selectedDate: String? = null,
    val currency: CurrencyOption = CURRENCIES[0]
)

@OptIn(ExperimentalCoroutinesApi::class)
class MonthViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = ExpenseRepository(AppDb.get(app).dao())
    private val settings = SettingsRepo.get(app)

    private val month = MutableStateFlow(YearMonth.now())
    private val selected = MutableStateFlow<String?>(null)

    private val _messages = Channel<UiMessage>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    val state: StateFlow<MonthUiState> = combine(
        month.flatMapLatest { m -> repo.forMonth(m).map { list -> m to list } },
        selected,
        settings.currency
    ) { (m, list), sel, cur ->
        val grid = buildGrid(list)
        val total = list.sumOf { it.amount }
        val now = YearMonth.now()
        val daysSoFar = when {
            m == now -> LocalDate.now().dayOfMonth
            m.isBefore(now) -> m.lengthOfMonth()
            else -> 0
        }
        MonthUiState(
            month = m,
            expenses = list,
            grid = grid,
            remarks = list.filter { it.remark.isNotBlank() }
                .groupBy({ it.date }, { it.remark })
                .mapValues { it.value.joinToString(", ") },
            categoryTotals = CATEGORIES.associateWith { c -> grid.values.sumOf { it[c] ?: 0.0 } },
            grandTotal = total,
            days = list.groupBy { it.date }
                .map { (d, items) -> DayGroup(LocalDate.parse(d), items.sumOf { it.amount }, items.sortedByDescending { it.id }) }
                .sortedByDescending { it.date },
            byCategory = list.groupBy { it.category }
                .map { (c, items) -> c to items.sumOf { it.amount } }
                .sortedByDescending { it.second },
            dailyAverage = if (daysSoFar > 0) total / daysSoFar else 0.0,
            selectedDate = sel,
            currency = cur
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MonthUiState())

    fun prevMonth() = month.update { it.minusMonths(1) }
    fun nextMonth() = month.update { it.plusMonths(1) }
    fun selectDate(d: String?) { selected.value = d }

    fun update(e: Expense) = viewModelScope.launch {
        repo.update(e)
        _messages.send(UiMessage("Changes saved"))
    }

    fun delete(e: Expense) = viewModelScope.launch {
        repo.delete(e)
        _messages.send(
            UiMessage("Deleted ${e.category} ${formatMoney(e.amount, settings.currency.value)}") {
                viewModelScope.launch { repo.add(e) }   // same id, so it comes back exactly as it was
            }
        )
    }
}
