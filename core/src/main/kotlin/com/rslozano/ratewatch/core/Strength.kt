package com.rslozano.ratewatch.core

data class StrengthScore(val currency: String, val averagePercent: Double)

object Strength {
    /** Percent change of [pair] over the last [days], or null if the history does not reach back that far. */
    fun change(history: List<RateTable>, pair: CurrencyPair, days: Int): Double? {
        val now = history.lastOrNull() ?: return null
        val then = history.lastOrNull { it.asOf <= now.asOf - days * SECONDS_PER_DAY } ?: return null
        return percentChange(then.rate(pair) ?: return null, now.rate(pair) ?: return null)
    }

    /** Each currency's average percent change against all the others, strongest first. */
    fun rank(history: List<RateTable>, currencies: List<String>, days: Int): List<StrengthScore>? =
        currencies.mapNotNull { currency ->
            val changes = currencies.filter { it != currency }
                .mapNotNull { change(history, CurrencyPair(currency, it), days) }
            if (changes.isEmpty()) null else StrengthScore(currency, changes.average())
        }.sortedByDescending { it.averagePercent }.ifEmpty { null }
}
