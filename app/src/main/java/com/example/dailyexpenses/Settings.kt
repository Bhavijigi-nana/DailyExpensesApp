package com.example.dailyexpenses

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Currency
import java.util.Locale

data class CurrencyOption(val code: String, val symbol: String, val name: String)

val CURRENCIES = listOf(
    CurrencyOption("INR", "₹", "Indian Rupee"),
    CurrencyOption("BND", "$", "Brunei Dollars"),
    CurrencyOption("MYR", "RM ", "Malaysian Ringgit"),
    CurrencyOption("USD", "$", "US Dollar"),
    CurrencyOption("EUR", "€", "Euro"),
    CurrencyOption("GBP", "£", "British Pound"),
    CurrencyOption("AED", "AED ", "UAE Dirham"),
    CurrencyOption("SAR", "SAR ", "Saudi Riyal"),
    CurrencyOption("JPY", "¥", "Japanese Yen"),
    CurrencyOption("AUD", "A$", "Australian Dollar"),
    CurrencyOption("CAD", "C$", "Canadian Dollar"),
    CurrencyOption("SGD", "S$", "Singapore Dollar"),
    CurrencyOption("CHF", "CHF ", "Swiss Franc"),
)

fun currencyFor(code: String?): CurrencyOption =
    CURRENCIES.firstOrNull { it.code == code } ?: CURRENCIES[0]

/** "₹1,250" for whole amounts, "₹1,250.50" otherwise. */
fun formatMoney(v: Double, c: CurrencyOption): String {
    val num = if (v % 1.0 == 0.0) "%,.0f".format(v) else "%,.2f".format(v)
    return c.symbol + num
}

const val MAX_CATEGORY_LEN = 20

/** Catch-all category: can't be renamed or deleted, and a deleted category's expenses move into it. */
const val FALLBACK_CATEGORY = "Others"

/** Tidied name for a new category, or null when it's blank or already exists (ignoring case). */
fun cleanCategoryName(raw: String, existing: List<String>): String? {
    val name = raw.trim().replace(Regex("\\s+"), " ").take(MAX_CATEGORY_LEN)
    return name.takeIf { it.isNotEmpty() && existing.none { e -> e.equals(it, ignoreCase = true) } }
}

/** Small key-value store for user preferences (home currency, last-used exchange rates, own categories). */
class SettingsRepo private constructor(ctx: Context) {
    private val sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _currency = MutableStateFlow(
        currencyFor(sp.getString(KEY_CURRENCY, null) ?: localeCurrencyCode())
    )
    val currency: StateFlow<CurrencyOption> = _currency.asStateFlow()

    fun setCurrency(c: CurrencyOption) {
        sp.edit().putString(KEY_CURRENCY, c.code).apply()
        _currency.value = c
    }

    // The whole list, editable. Until it's first changed: the built-ins, plus any added by the earlier "+" version.
    private val _categories = MutableStateFlow(
        sp.getString(KEY_CATEGORY_LIST, null)?.let(::splitLines)?.let(::sabjiToVegetables)
            ?: (CATEGORIES + splitLines(sp.getString(KEY_CATEGORIES, null).orEmpty()))
    )

    // A list saved before the rename still says "Sabji"; the database rows are renamed by AppDb's migration.
    // shortcut: also renames a "Sabji" the user re-adds after deleting Vegetables; fine unless someone does that.
    private fun sabjiToVegetables(list: List<String>) =
        if ("Sabji" in list && "Vegetables" !in list) list.map { if (it == "Sabji") "Vegetables" else it } else list
    val categories: StateFlow<List<String>> = _categories.asStateFlow()

    /** Adds a category and returns its tidied name, or null if it's blank or a duplicate. */
    fun addCategory(raw: String): String? {
        val name = cleanCategoryName(raw, _categories.value) ?: return null
        saveCategories(_categories.value + name)
        return name
    }

    /** Renames in place; returns the new name, or null if blank, a duplicate, or [old] can't be changed. */
    fun renameCategory(old: String, raw: String): String? {
        if (old == FALLBACK_CATEGORY || old !in _categories.value) return null
        val name = cleanCategoryName(raw, _categories.value - old) ?: return null
        saveCategories(_categories.value.map { if (it == old) name else it })
        return name
    }

    /** Removes [name] from the list; "Others" stays because deleted categories' expenses move there. */
    fun removeCategory(name: String): Boolean {
        if (name == FALLBACK_CATEGORY || name !in _categories.value) return false
        saveCategories(_categories.value - name)
        return true
    }

    private fun saveCategories(list: List<String>) {
        sp.edit().putString(KEY_CATEGORY_LIST, list.joinToString("\n")).apply()
        _categories.value = list
    }

    private fun splitLines(s: String) = s.split("\n").filter { it.isNotBlank() }

    fun lastForeignCurrency(): String = sp.getString(KEY_FOREIGN, null) ?: "USD"

    fun lastRate(from: String, to: String): String = sp.getString("rate_${from}_$to", null) ?: ""

    fun saveRate(from: String, to: String, rate: String) {
        sp.edit().putString("rate_${from}_$to", rate).putString(KEY_FOREIGN, from).apply()
    }

    private fun localeCurrencyCode(): String? =
        runCatching { Currency.getInstance(Locale.getDefault()).currencyCode }.getOrNull()

    companion object {
        private const val KEY_CURRENCY = "currency"
        private const val KEY_FOREIGN = "foreign_currency"
        private const val KEY_CATEGORIES = "custom_categories"  // older format: only the added ones
        private const val KEY_CATEGORY_LIST = "categories"

        @Volatile private var inst: SettingsRepo? = null
        fun get(ctx: Context): SettingsRepo = inst ?: synchronized(this) {
            inst ?: SettingsRepo(ctx.applicationContext).also { inst = it }
        }
    }
}
