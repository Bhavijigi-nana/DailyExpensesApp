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

/** What the user is typing. */
data class AddForm(
    val date: LocalDate = LocalDate.now(),
    val category: String = CATEGORIES[0],
    val amount: String = "",
    val remark: String = "",
    // Optional "paid in another currency" converter
    val convert: Boolean = false,
    val foreignCode: String = "USD",
    val foreignAmount: String = "",
    val rate: String = ""
) {
    /** Foreign amount × rate, or null until both are filled in. */
    val converted: Double?
        get() {
            val a = foreignAmount.toDoubleOrNull() ?: return null
            val r = rate.toDoubleOrNull() ?: return null
            return Math.round(a * r * 100) / 100.0
        }

    /** The amount that will actually be saved. */
    val finalAmount: Double?
        get() = (if (convert) converted else amount.toDoubleOrNull())?.takeIf { it > 0 }
}

data class AddUiState(
    val form: AddForm = AddForm(),
    val currency: CurrencyOption = CURRENCIES[0],
    val dayEntries: List<Expense> = emptyList(),
    val categories: List<String> = CATEGORIES
) {
    val dayTotal: Double get() = dayEntries.sumOf { it.amount }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AddExpenseViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = ExpenseRepository(AppDb.get(app).dao())
    private val settings = SettingsRepo.get(app)

    // First category from the user's list, in case the default "Grocery" was renamed or deleted.
    private val form = MutableStateFlow(
        AddForm(category = settings.categories.value.first(), foreignCode = settings.lastForeignCurrency())
    )

    private val _messages = Channel<UiMessage>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    val state: StateFlow<AddUiState> = combine(
        form,
        settings.currency,
        form.map { it.date }.distinctUntilChanged().flatMapLatest { repo.forDay(it) },
        settings.categories
    ) { f, cur, entries, cats -> AddUiState(f, cur, entries, cats) }
        .stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5000),
            AddUiState(form.value, settings.currency.value, categories = settings.categories.value)
        )

    fun onDate(d: LocalDate) = form.update { it.copy(date = d) }
    fun onCategory(c: String) = form.update { it.copy(category = c) }
    fun addCategory(name: String) { settings.addCategory(name)?.let(::onCategory) }  // and select it

    /** Renames the category everywhere, past expenses included. */
    fun renameCategory(old: String, new: String) {
        val name = settings.renameCategory(old, new) ?: return
        form.update { if (it.category == old) it.copy(category = name) else it }
        viewModelScope.launch { repo.moveCategory(old, name) }
    }

    /** Removes the category; its past expenses move to "Others" so no spending drops out of the totals. */
    fun deleteCategory(c: String) {
        if (!settings.removeCategory(c)) return
        form.update { if (it.category == c) it.copy(category = settings.categories.value.first()) else it }
        viewModelScope.launch {
            repo.moveCategory(c, FALLBACK_CATEGORY)
            _messages.send(UiMessage("Deleted $c · its expenses are now in $FALLBACK_CATEGORY"))
        }
    }
    fun onAmount(a: String) = form.update { it.copy(amount = a) }
    fun onRemark(r: String) = form.update { it.copy(remark = r) }
    fun onForeignAmount(a: String) = form.update { it.copy(foreignAmount = a) }
    fun onRate(r: String) = form.update { it.copy(rate = r) }

    fun onConvert(on: Boolean) = form.update {
        it.copy(convert = on, rate = it.rate.ifBlank { settings.lastRate(it.foreignCode, home()) })
    }

    fun onForeignCurrency(code: String) = form.update {
        it.copy(foreignCode = code, rate = settings.lastRate(code, home()))
    }

    private fun home() = settings.currency.value.code

    fun save() {
        val f = form.value
        val amt = f.finalAmount
        if (amt == null) {
            _messages.trySend(UiMessage(if (f.convert) "Enter the amount and exchange rate" else "Enter an amount"))
            return
        }
        val remark = if (f.convert) {
            listOf(f.remark.trim(), "${f.foreignCode} ${f.foreignAmount} @ ${f.rate}")
                .filter { it.isNotBlank() }.joinToString(" · ")
        } else f.remark.trim()

        viewModelScope.launch {
            val e = Expense(date = f.date.toString(), category = f.category, amount = amt, remark = remark)
            val id = repo.add(e)
            if (f.convert) settings.saveRate(f.foreignCode, home(), f.rate)
            form.update { it.copy(amount = "", remark = "", foreignAmount = "") }
            _messages.send(
                UiMessage("Saved ${formatMoney(amt, settings.currency.value)} · ${f.category}") {
                    viewModelScope.launch { repo.delete(e.copy(id = id)) }
                }
            )
        }
    }
}
