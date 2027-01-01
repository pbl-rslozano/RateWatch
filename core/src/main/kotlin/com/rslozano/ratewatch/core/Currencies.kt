package com.rslozano.ratewatch.core

import java.math.BigDecimal
import java.math.MathContext
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** The currencies offered in the app. */
val CURRENCIES = listOf(
    "USD", "EUR", "GBP", "PHP", "SAR", "AED", "KWD", "QAR", "BHD", "OMR", "JOD", "INR", "PKR", "BDT", "LKR", "NPR",
    "JPY", "CNY", "HKD", "KRW", "TWD", "SGD", "MYR", "IDR", "THB", "VND", "AUD", "NZD", "CAD", "CHF",
    "SEK", "NOK", "DKK", "PLN", "TRY", "EGP", "ZAR", "BRL", "MXN",
)

private val FIXED_TO_USD = setOf("USD", "SAR", "AED", "QAR", "BHD", "OMR", "JOD")

/** True when both currencies are held at a fixed rate to the dollar, so the pair practically never moves. */
val CurrencyPair.isFixed get() = base in FIXED_TO_USD && quote in FIXED_TO_USD

/** Five significant digits, or more for large numbers, always in Latin digits. */
fun formatRate(rate: Double): String {
    val decimals = when {
        rate >= 1000 -> 2
        rate >= 10 -> 3
        rate >= 1 -> 4
        else -> BigDecimal(rate).round(MathContext(5)).stripTrailingZeros().scale().coerceIn(4, 10)
    }
    return DecimalFormat("#,##0." + "#".repeat(decimals), DecimalFormatSymbols(Locale.US)).format(rate)
}
