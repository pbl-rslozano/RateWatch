package com.rslozano.ratewatch.core

import org.junit.Assert.*
import org.junit.Test

class StrengthTest {
    private val day = 86_400L
    private fun t(d: Long, vararg r: kotlin.Pair<String, Double>) = RateTable("s", d * day, mapOf("USD" to 1.0, *r))

    @Test fun `a currency that gained against every other ranks first`() {
        // One dollar buys fewer euros and more pesos than before: EUR gained, PHP lost.
        val history = listOf(t(1, "EUR" to 1.0, "PHP" to 50.0), t(8, "EUR" to 0.8, "PHP" to 62.5))
        val scores = Strength.rank(history, listOf("USD", "EUR", "PHP"), 7)!!
        assertEquals(listOf("EUR", "USD", "PHP"), scores.map { it.currency })
        // EUR/USD 1 -> 1.25 is +25%; EUR/PHP 50 -> 78.125 is +56.25%; the average is 40.625%.
        assertEquals(40.625, scores[0].averagePercent, 1e-9)
    }

    @Test fun `a currency without rates is left out instead of counted as no change`() {
        val history = listOf(t(1, "EUR" to 1.0), t(8, "EUR" to 0.8, "PHP" to 60.0))
        val scores = Strength.rank(history, listOf("USD", "EUR", "PHP"), 7)!!
        assertEquals(setOf("USD", "EUR"), scores.map { it.currency }.toSet())
        assertEquals(25.0, scores[0].averagePercent, 1e-9)
    }

    @Test fun `there is no ranking until the period is covered`() {
        assertNull(Strength.rank(listOf(t(1, "EUR" to 1.0), t(3, "EUR" to 1.0)), listOf("USD", "EUR"), 7))
    }

    @Test fun `pairs fixed to the dollar are recognised, others are not`() {
        assertTrue(CurrencyPair("USD", "SAR").isFixed)
        assertTrue(CurrencyPair("AED", "SAR").isFixed)
        assertFalse(CurrencyPair("SAR", "PHP").isFixed)
        assertFalse(CurrencyPair("USD", "KWD").isFixed)
    }

    @Test fun `rates are shown with a sensible number of digits`() {
        assertEquals("58.912", formatRate(58.9123))
        assertEquals("1.1568", formatRate(1.15678))
        assertEquals("0.017032", formatRate(0.0170321))
        assertEquals("16,250.5", formatRate(16250.5))
    }
}
