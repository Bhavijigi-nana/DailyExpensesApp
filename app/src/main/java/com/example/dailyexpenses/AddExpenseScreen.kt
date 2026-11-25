package com.example.dailyexpenses

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.dailyexpenses.viewmodel.AddExpenseViewModel
import com.example.dailyexpenses.viewmodel.AddUiState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun AddExpenseScreen(vm: AddExpenseViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    AddExpenseContent(
        state = state,
        onDate = vm::onDate,
        onCategory = vm::onCategory,
        onAmount = vm::onAmount,
        onRemark = vm::onRemark,
        onSave = vm::save,
        onMessageShown = vm::messageShown
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddExpenseContent(
    state: AddUiState,
    onDate: (LocalDate) -> Unit,
    onCategory: (String) -> Unit,
    onAmount: (String) -> Unit,
    onRemark: (String) -> Unit,
    onSave: () -> Unit,
    onMessageShown: () -> Unit
) {
    val snackbar = remember { SnackbarHostState() }
    var showPicker by remember { mutableStateOf(false) }   // purely visual state stays in the View
    var menuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); onMessageShown() }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Add expense", style = MaterialTheme.typography.headlineSmall)

            OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Date: ${state.date}")
            }

            Box {
                OutlinedButton(onClick = { menuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Category: ${state.category}")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    CATEGORIES.forEach { c ->
                        DropdownMenuItem(text = { Text(c) }, onClick = { onCategory(c); menuOpen = false })
                    }
                }
            }

            OutlinedTextField(
                value = state.amount, onValueChange = onAmount,
                label = { Text("Amount") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = state.remark, onValueChange = onRemark,
                label = { Text("Remark (optional)") }, modifier = Modifier.fillMaxWidth()
            )
            Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) { Text("Save") }
        }
    }

    if (showPicker) {
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = state.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let {
                        onDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = picker) }
    }
}