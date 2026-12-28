package com.example.dailyexpenses

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.dailyexpenses.viewmodel.EXPORT_NAME
import com.example.dailyexpenses.viewmodel.MonthUiState
import com.example.dailyexpenses.viewmodel.MonthViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun MonthGridScreen(snackbar: SnackbarHostState, vm: MonthViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var tableView by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(vm) {
        vm.messages.collect { launch { snackbar.show(it) } }
    }

    // Android 8-9 can't write to Downloads without a storage permission, so they get the "Save as" screen.
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(XLSX_MIME)) { uri ->
        uri?.let(vm::export)
    }

    Column(Modifier.fillMaxSize()) {
        MonthHeader(
            state, tableView, vm::prevMonth, vm::nextMonth,
            onExport = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) vm.exportToDownloads()
                else exportLauncher.launch(EXPORT_NAME)
            }
        ) { tableView = !tableView }
        when {
            state.expenses.isEmpty() -> EmptyMonth(state)
            tableView -> MonthTable(state, onSelect = vm::selectDate)
            else -> MonthList(state, onEdit = { editingId = it.id })
        }
    }

    // Table view: tap a day to see its entries
    state.selectedDate?.let { day ->
        DayDialog(
            day = day,
            items = state.expenses.filter { it.date == day },
            currency = state.currency,
            onEdit = { vm.selectDate(null); editingId = it.id },
            onDismiss = { vm.selectDate(null) }
        )
    }

    editingId?.let { id ->
        val e = state.expenses.firstOrNull { it.id == id }
        if (e == null) {
            LaunchedEffect(id) { editingId = null }
        } else {
            EditExpenseSheet(
                expense = e,
                currency = state.currency,
                categories = state.categories,
                onSave = { vm.update(it); editingId = null },
                onDelete = { vm.delete(it); editingId = null },
                onDismiss = { editingId = null }
            )
        }
    }
}

@Composable
private fun MonthHeader(
    state: MonthUiState,
    tableView: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onExport: () -> Unit,
    onToggleView: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onPrev) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
        }
        Text(
            state.month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onNext) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
        }
        IconButton(onClick = onExport) {
            Icon(Icons.Filled.FileDownload, contentDescription = "Download all months as Excel file")
        }
        IconButton(onClick = onToggleView) {
            if (tableView) Icon(Icons.AutoMirrored.Filled.ViewList, contentDescription = "Show as list")
            else Icon(Icons.Filled.TableChart, contentDescription = "Show as table")
        }
    }
}

@Composable
private fun EmptyMonth(state: MonthUiState) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Filled.ReceiptLong, contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(64.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "No expenses in ${state.month.format(DateTimeFormatter.ofPattern("MMMM"))}",
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            "Use the Add tab to log your first one.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ---------- List view ----------

@Composable
private fun MonthList(state: MonthUiState, onEdit: (Expense) -> Unit) {
    val cur = state.currency
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item { SummaryCard(state) }
        state.days.forEach { day ->
            item(key = "h-${day.date}") {
                Row(
                    Modifier.fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(friendlyDate(day.date), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    Text(formatMoney(day.total, cur), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
            items(day.items, key = { it.id }) { e -> ExpenseRow(e, cur, onClick = { onEdit(e) }) }
        }
        item {
            Text(
                "Tap an entry to edit or delete it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            )
        }
    }
}

@Composable
private fun SummaryCard(state: MonthUiState) {
    val cur = state.currency
    Card(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Spent this month", style = MaterialTheme.typography.labelLarge)
            Text(formatMoney(state.grandTotal, cur), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text(
                buildString {
                    if (state.dailyAverage > 0) append("${formatMoney(state.dailyAverage, cur)}/day on average · ")
                    append("${state.expenses.size} entries")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            val max = state.byCategory.firstOrNull()?.second ?: 1.0
            state.byCategory.forEach { (c, v) -> CategoryBar(c, v, (v / max).toFloat(), cur) }
        }
    }
}

@Composable
private fun CategoryBar(category: String, value: Double, fraction: Float, cur: CurrencyOption) {
    val color = categoryStyle(category).color
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        CategoryIcon(category, size = 28.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row {
                Text(category, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(formatMoney(value, cur), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(2.dp))
            Box(
                Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                    .background(color.copy(alpha = 0.15f))
            ) {
                Box(Modifier.fillMaxWidth(fraction.coerceIn(0.02f, 1f)).fillMaxHeight().background(color))
            }
        }
    }
}

// ---------- Table view (the original spreadsheet) ----------

private val DATE_W = 72.dp
private val CELL_W = 80.dp
private val REMARK_W = 160.dp
private val tableDayFmt = DateTimeFormatter.ofPattern("d EEE")

@Composable
private fun Cell(
    text: String, width: Dp, bold: Boolean = false,
    background: Color = Color.Transparent, onClick: (() -> Unit)? = null
) {
    Box(
        Modifier
            .width(width).height(40.dp)
            .background(background)
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(text, fontSize = 13.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
    }
}

private fun num(v: Double, blankIfZero: Boolean = false) =
    if (blankIfZero && v == 0.0) "" else if (v % 1.0 == 0.0) "%,.0f".format(v) else "%,.2f".format(v)

@Composable
private fun MonthTable(state: MonthUiState, onSelect: (String?) -> Unit) {
    val header = MaterialTheme.colorScheme.surfaceVariant
    val todayBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
    val today = LocalDate.now().toString()

    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        Text(
            "Amounts in ${state.currency.code}. Tap a day to see or edit its entries.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.horizontalScroll(rememberScrollState())) {
                Row {
                    Cell("Date", DATE_W, bold = true, background = header)
                    state.categories.forEach { Cell(it, CELL_W, bold = true, background = header) }
                    Cell("Total", CELL_W, bold = true, background = header)
                    Cell("Remarks", REMARK_W, bold = true, background = header)
                }
                for (day in 1..state.month.lengthOfMonth()) {
                    val d = state.month.atDay(day)
                    val key = d.toString()
                    val dayMap = state.grid[key] ?: emptyMap()
                    val bg = if (key == today) todayBg else Color.Transparent
                    Row {
                        Cell(d.format(tableDayFmt), DATE_W, background = bg, onClick = { onSelect(key) })
                        state.categories.forEach { c ->
                            Cell(num(dayMap[c] ?: 0.0, blankIfZero = true), CELL_W, background = bg, onClick = { onSelect(key) })
                        }
                        Cell(num(dayMap.values.sum(), blankIfZero = true), CELL_W, bold = true, background = bg)
                        Cell(state.remarks[key] ?: "", REMARK_W, background = bg)
                    }
                }
                Row {
                    Cell("Total", DATE_W, bold = true, background = header)
                    state.categories.forEach { c -> Cell(num(state.categoryTotals[c] ?: 0.0), CELL_W, bold = true, background = header) }
                    Cell(num(state.grandTotal), CELL_W, bold = true, background = header)
                    Cell("", REMARK_W, background = header)
                }
            }
        }
    }
}

@Composable
private fun DayDialog(
    day: String,
    items: List<Expense>,
    currency: CurrencyOption,
    onEdit: (Expense) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text(friendlyDate(LocalDate.parse(day))) },
        text = {
            if (items.isEmpty()) Text("Nothing logged on this day.")
            else Column {
                items.forEach { e -> ExpenseRow(e, currency, horizontalPadding = 0.dp, onClick = { onEdit(e) }) }
            }
        }
    )
}

// ---------- Edit ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditExpenseSheet(
    expense: Expense,
    currency: CurrencyOption,
    categories: List<String>,
    onSave: (Expense) -> Unit,
    onDelete: (Expense) -> Unit,
    onDismiss: () -> Unit
) {
    var date by remember(expense.id) { mutableStateOf(LocalDate.parse(expense.date)) }
    var category by remember(expense.id) { mutableStateOf(expense.category) }
    var amount by remember(expense.id) { mutableStateOf(plainAmount(expense.amount)) }
    var remark by remember(expense.id) { mutableStateOf(expense.remark) }
    val amt = amount.toDoubleOrNull()?.takeIf { it > 0 }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Edit expense", style = MaterialTheme.typography.titleLarge)
            DateSelector(date) { date = it }
            AmountField(amount, { amount = it }, currency, Modifier.fillMaxWidth())
            CategoryGrid(categories, category, { category = it })
            OutlinedTextField(
                value = remark, onValueChange = { remark = it },
                label = { Text("Note (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { onDelete(expense) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.height(52.dp)
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Delete")
                }
                Button(
                    onClick = {
                        amt?.let {
                            onSave(expense.copy(date = date.toString(), category = category, amount = it, remark = remark.trim()))
                        }
                    },
                    enabled = amt != null,
                    modifier = Modifier.weight(1f).height(52.dp)
                ) { Text("Save changes") }
            }
        }
    }
}
