package com.example.dailyexpenses.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailyexpenses.AppDb
import com.example.dailyexpenses.CATEGORIES
import com.example.dailyexpenses.Expense
import com.example.dailyexpenses.model.ExpenseRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class AddUiState(
    val date: LocalDate = LocalDate.now(),
    val category: String = CATEGORIES[0],
    val amount: String = "",
    val remark: String = "",
    val message: String? = null
)

class AddExpenseViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = ExpenseRepository(AppDb.get(app).dao())

    private val _state = MutableStateFlow(AddUiState())
    val state: StateFlow<AddUiState> = _state.asStateFlow()

    fun onDate(d: LocalDate) = _state.update { it.copy(date = d) }
    fun onCategory(c: String) = _state.update { it.copy(category = c) }
    fun onAmount(a: String) = _state.update { it.copy(amount = a) }
    fun onRemark(r: String) = _state.update { it.copy(remark = r) }
    fun messageShown() = _state.update { it.copy(message = null) }

    fun save() {
        val s = _state.value
        val amt = s.amount.toDoubleOrNull()
        if (amt == null || amt <= 0) {
            _state.update { it.copy(message = "Enter a valid amount") }
            return
        }
        viewModelScope.launch {
            repo.add(
                Expense(
                    date = s.date.toString(),
                    category = s.category,
                    amount = amt,
                    remark = s.remark
                )
            )
            _state.update { it.copy(amount = "", remark = "", message = "Saved") }
        }
    }
}