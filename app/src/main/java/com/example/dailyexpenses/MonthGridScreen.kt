package com.example.dailyexpenses


import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.dailyexpenses.viewmodel.MonthUiState
import com.example.dailyexpenses.viewmodel.MonthViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter


private val DATE_W = 90.dp
private val CELL_W = 80.dp
private val REMARK_W = 160.dp
private val dayFmt = DateTimeFormatter.ofPattern("d-MMM-yy")


@Composable
private fun Cell(text: String, width: Dp, bold: Boolean = false, onClick: (() -> Unit)? = null) {
    Box(
        Modifier
            .width(width).height(36.dp)
            .border(0.5.dp, Color.Gray)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(text, fontSize = 12.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
    }
}

private fun money(v: Double, blankIfZero: Boolean = false) =
    if (blankIfZero && v == 0.0) "" else "%.2f".format(v)

@Composable
fun MonthGridScreen(vm: MonthViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    MonthGridContent(
        state = state,
        onPrev = vm::prevMonth,
        onNext = vm::nextMonth,
        onSelect = vm::selectDate,
        onDelete = vm::delete
    )
}

@Composable
private fun MonthGridContent(
    state: MonthUiState,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSelect: (String?) -> Unit,
    onDelete: (Expense) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = onPrev) { Text("<") }
            Text(state.month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onNext) { Text(">") }
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.horizontalScroll(rememberScrollState())) {
                Row {
                    Cell("Date", DATE_W, bold = true)
                    CATEGORIES.forEach { Cell(it, CELL_W, bold = true) }
                    Cell("Total", CELL_W, bold = true)
                    Cell("Remarks", REMARK_W, bold = true)
                }
                for (day in 1..state.month.lengthOfMonth()) {
                    val d = state.month.atDay(day)
                    val key = d.toString()
                    val dayMap = state.grid[key] ?: emptyMap()
                    Row {
                        Cell(d.format(dayFmt), DATE_W, onClick = { onSelect(key) })
                        CATEGORIES.forEach { c ->
                            Cell(money(dayMap[c] ?: 0.0, blankIfZero = true), CELL_W, onClick = { onSelect(key) })
                        }
                        Cell(money(dayMap.values.sum()), CELL_W, bold = true)
                        Cell(state.remarks[key] ?: "", REMARK_W)
                    }
                }
                Row {
                    Cell("Total", DATE_W, bold = true)
                    CATEGORIES.forEach { c -> Cell(money(state.categoryTotals[c] ?: 0.0), CELL_W, bold = true) }
                    Cell(money(state.grandTotal), CELL_W, bold = true)
                    Cell("", REMARK_W)
                }
            }
        }
    }

    state.selectedDate?.let { day ->
        val items = state.expenses.filter { it.date == day }
        AlertDialog(
            onDismissRequest = { onSelect(null) },
            confirmButton = { TextButton(onClick = { onSelect(null) }) { Text("Close") } },
            title = { Text(LocalDate.parse(day).format(dayFmt)) },
            text = {
                if (items.isEmpty()) Text("No entries")
                else Column {
                    items.forEach { e ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${e.category}: ${money(e.amount)}" +
                                    if (e.remark.isNotBlank()) " (${e.remark})" else "")
                            TextButton(onClick = { onDelete(e) }) { Text("Delete") }
                        }
                    }
                }
            }
        )
    }
}

