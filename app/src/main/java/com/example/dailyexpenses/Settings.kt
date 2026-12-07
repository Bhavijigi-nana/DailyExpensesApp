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

/** Small key-value store for user preferences (home currency, last-used exchange rates). */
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

        @Volatile private var inst: SettingsRepo? = null
        fun get(ctx: Context): SettingsRepo = inst ?: synchronized(this) {
            inst ?: SettingsRepo(ctx.applicationContext).also { inst = it }
        }
    }
}
