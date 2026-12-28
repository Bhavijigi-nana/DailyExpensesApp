package com.example.dailyexpenses

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.dailyexpenses.viewmodel.AddExpenseViewModel
import com.example.dailyexpenses.viewmodel.AddForm
import com.example.dailyexpenses.viewmodel.AddUiState
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun AddExpenseScreen(snackbar: SnackbarHostState, vm: AddExpenseViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(vm) {
        vm.messages.collect { launch { snackbar.show(it) } }
    }

    AddExpenseContent(
        state = state,
        onDate = vm::onDate,
        onCategory = vm::onCategory,
        categoryEditing = remember(vm) { CategoryEditing(vm::addCategory, vm::renameCategory, vm::deleteCategory) },
        onAmount = vm::onAmount,
        onRemark = vm::onRemark,
        onConvert = vm::onConvert,
        onForeignCurrency = vm::onForeignCurrency,
        onForeignAmount = vm::onForeignAmount,
        onRate = vm::onRate,
        onSave = vm::save
    )
}

@Composable
private fun AddExpenseContent(
    state: AddUiState,
    onDate: (LocalDate) -> Unit,
    onCategory: (String) -> Unit,
    categoryEditing: CategoryEditing,
    onAmount: (String) -> Unit,
    onRemark: (String) -> Unit,
    onConvert: (Boolean) -> Unit,
    onForeignCurrency: (String) -> Unit,
    onForeignAmount: (String) -> Unit,
    onRate: (String) -> Unit,
    onSave: () -> Unit
) {
    val f = state.form
    val cur = state.currency
    val amountFocus = remember { FocusRequester() }

    // Put the cursor in the amount box right away - it's what you type most.
    LaunchedEffect(Unit) { runCatching { amountFocus.requestFocus() } }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        DateSelector(f.date, onDate)

        if (!f.convert) {
            AmountField(
                value = f.amount, onValueChange = onAmount, currency = cur,
                onDone = onSave,
                modifier = Modifier.fillMaxWidth().focusRequester(amountFocus)
            )
        } else {
            ConverterCard(f, cur, onForeignCurrency, onForeignAmount, onRate, onSave, Modifier.focusRequester(amountFocus))
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Paid in another currency",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Switch(checked = f.convert, onCheckedChange = onConvert)
        }

        Text("Category", style = MaterialTheme.typography.titleSmall)
        CategoryGrid(state.categories, selected = f.category, onSelect = onCategory, editing = categoryEditing)
        Text(
            "Long-press a category to rename or delete it.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = f.remark, onValueChange = onRemark,
            label = { Text("Note (optional)") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )

        val saveAmount = f.finalAmount
        Button(
            onClick = onSave,
            enabled = saveAmount != null,
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Icon(Icons.Filled.Check, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                if (saveAmount != null) "Save ${formatMoney(saveAmount, cur)}" else "Save",
                style = MaterialTheme.typography.titleMedium
            )
        }

        // What's already logged for the chosen day
        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Spent ${friendlyDate(f.date).lowercaseIfRelative()}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(formatMoney(state.dayTotal, cur), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        if (state.dayEntries.isEmpty()) {
            Text(
                "Nothing logged yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column {
                state.dayEntries.forEach { ExpenseRow(it, cur, horizontalPadding = 0.dp) }
            }
        }
    }
}

private fun String.lowercaseIfRelative() =
    if (this == "Today" || this == "Yesterday") lowercase() else "on $this"

@Composable
private fun ConverterCard(
    f: AddForm,
    home: CurrencyOption,
    onForeignCurrency: (String) -> Unit,
    onForeignAmount: (String) -> Unit,
    onRate: (String) -> Unit,
    onSave: () -> Unit,
    focusModifier: Modifier
) {
    val foreign = currencyFor(f.foreignCode)
    var menuOpen by remember { mutableStateOf(false) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    OutlinedButton(onClick = { menuOpen = true }) {
                        Text(foreign.code)
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose currency")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        CURRENCIES.filter { it.code != home.code }.forEach { c ->
                            DropdownMenuItem(
                                text = { Text("${c.code} – ${c.name}") },
                                onClick = { onForeignCurrency(c.code); menuOpen = false }
                            )
                        }
                    }
                }
                AmountField(
                    value = f.foreignAmount, onValueChange = onForeignAmount, currency = foreign,
                    label = "Amount paid", large = false,
                    modifier = Modifier.weight(1f).then(focusModifier)
                )
            }
            AmountField(
                value = f.rate, onValueChange = onRate, currency = home,
                label = "1 ${foreign.code} = ? ${home.code}", maxDecimals = 4, large = false,
                onDone = onSave, modifier = Modifier.fillMaxWidth()
            )
            Text(
                f.converted?.let { "= ${formatMoney(it, home)}" } ?: "Enter the amount and today's rate",
                style = MaterialTheme.typography.titleLarge
            )
        }
    }
}
