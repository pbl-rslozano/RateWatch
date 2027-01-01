package com.rslozano.ratewatch.core

import kotlinx.serialization.Serializable

@Serializable
data class CurrencyPair(val base: String, val quote: String) {
    fun inverse() = CurrencyPair(quote, base)
    override fun toString() = "$base/$quote"
}

/**
 * One snapshot of rates from one source: how much of each currency one US dollar buys.
 * Every pair can be worked out from it, so one request serves any number of pairs.
 */
@Serializable
data class RateTable(val source: String, val asOf: Long, val perUsd: Map<String, Double>) {
    fun rate(pair: CurrencyPair): Double? {
        val base = perUsd[pair.base] ?: return null
        val quote = perUsd[pair.quote] ?: return null
        return quote / base
    }
}
