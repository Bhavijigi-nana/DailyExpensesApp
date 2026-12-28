package com.example.dailyexpenses.viewmodel

import android.app.Application
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.provider.BaseColumns
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailyexpenses.*
import com.example.dailyexpenses.model.ExpenseRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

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
    val currency: CurrencyOption = CURRENCIES[0],
    val categories: List<String> = CATEGORIES,
    val monthTotals: List<Pair<YearMonth, Double>> = emptyList()  // every month, first to last recorded
)

/** Monthly totals from the first to the last recorded month; a month with nothing logged counts as 0. */
internal fun fillMonths(totals: List<MonthTotal>): List<Pair<YearMonth, Double>> {
    if (totals.isEmpty()) return emptyList()
    val byMonth = totals.associate { YearMonth.parse(it.month) to it.total }
    val last = byMonth.keys.max()
    return generateSequence(byMonth.keys.min()) { it.plusMonths(1) }.takeWhile { it <= last }
        .map { it to (byMonth[it] ?: 0.0) }.toList()
}

const val EXPORT_NAME = "Expenses.xlsx"

/**
 * Every month with spending on one sheet, oldest first, in the table-view layout:
 * header once, then per month a row per day, a bold total row, and a blank row before the next month.
 * Returns the rows (empty cell = null) and which rows are bold.
 */
internal fun allMonthsRows(all: List<Expense>, categories: List<String>): Pair<List<List<Any?>>, Set<Int>> {
    fun round(v: Double) = Math.round(v * 100) / 100.0   // no 462.49999 from summing doubles
    fun blankIfZero(v: Double) = if (v == 0.0) null else round(v)

    val rows = mutableListOf<List<Any?>>(listOf("Date") + categories + listOf("Total", "Remarks"))
    val bold = mutableSetOf(0)
    all.groupBy { YearMonth.from(LocalDate.parse(it.date)) }.toSortedMap().forEach { (month, list) ->
        if (rows.size > 1) rows += emptyList<Any?>()
        val grid = buildGrid(list)
        val remarks = list.filter { it.remark.isNotBlank() }.groupBy({ it.date }, { it.remark })
        for (day in 1..month.lengthOfMonth()) {
            val date = month.atDay(day)
            val m = grid[date.toString()].orEmpty()
            rows += listOf<Any?>(date) + categories.map { blankIfZero(m[it] ?: 0.0) } +
                listOf(blankIfZero(m.values.sum()), remarks[date.toString()]?.joinToString(", "))
        }
        bold += rows.size
        rows += listOf<Any?>("Total ${month.format(DateTimeFormatter.ofPattern("MMMM yyyy"))}") +
            categories.map { c -> round(list.filter { it.category == c }.sumOf { it.amount }) } +
            listOf(round(list.sumOf { it.amount }), null)
    }
    return rows to bold
}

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
        settings.currency,
        settings.categories,
        repo.monthTotals()
    ) { (m, list), sel, cur, cats, totals ->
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
            categoryTotals = cats.associateWith { c -> grid.values.sumOf { it[c] ?: 0.0 } },
            grandTotal = total,
            days = list.groupBy { it.date }
                .map { (d, items) -> DayGroup(LocalDate.parse(d), items.sumOf { it.amount }, items.sortedByDescending { it.id }) }
                .sortedByDescending { it.date },
            byCategory = list.groupBy { it.category }
                .map { (c, items) -> c to items.sumOf { it.amount } }
                .sortedByDescending { it.second },
            dailyAverage = if (daysSoFar > 0) total / daysSoFar else 0.0,
            selectedDate = sel,
            currency = cur,
            categories = cats,
            monthTotals = fillMonths(totals)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MonthUiState())

    fun prevMonth() = month.update { it.minusMonths(1) }
    fun nextMonth() = month.update { it.plusMonths(1) }
    fun showMonth(m: YearMonth) { month.value = m }
    fun selectDate(d: String?) { selected.value = d }

    fun update(e: Expense) = viewModelScope.launch {
        repo.update(e)
        _messages.send(UiMessage("Changes saved"))
    }

    /**
     * Android 10+: writes Downloads/Expenses.xlsx, replacing the copy this app saved last time.
     * The app only sees its own files there, so after a reinstall you'd get "Expenses (1).xlsx" once.
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun exportToDownloads() = writeExport("Saved to Downloads", mode = "wt") { r ->
        val downloads = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        r.query(downloads, arrayOf(BaseColumns._ID), "${MediaStore.MediaColumns.DISPLAY_NAME}=?", arrayOf(EXPORT_NAME), null)
            ?.use { c -> if (c.moveToFirst()) ContentUris.withAppendedId(downloads, c.getLong(0)) else null }
            ?: r.insert(downloads, ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, EXPORT_NAME)
                put(MediaStore.MediaColumns.MIME_TYPE, XLSX_MIME)
            })
    }

    /** Older Android: writes to the new file the user picked on the "Save as" screen. */
    fun export(uri: Uri) = writeExport("Exported", mode = "w") { uri }

    // mode "wt" truncates: an existing file that's shorter after rewriting must not keep old bytes (corrupt zip).
    private fun writeExport(done: String, mode: String, target: (ContentResolver) -> Uri?) = viewModelScope.launch {
        val msg = withContext(Dispatchers.IO) {
            val all = repo.all()
            if (all.isEmpty()) return@withContext "Nothing to export yet"
            runCatching {
                val (rows, bold) = allMonthsRows(all, settings.categories.value)
                val r = getApplication<Application>().contentResolver
                r.openOutputStream(target(r)!!, mode)!!.use { writeXlsx(it, "Expenses", rows, bold) }
            }.fold({ "$done: $EXPORT_NAME" }, { "Couldn't save the file" })
        }
        _messages.send(UiMessage(msg))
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
