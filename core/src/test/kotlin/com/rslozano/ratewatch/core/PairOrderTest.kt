package com.rslozano.ratewatch.core

import org.junit.Assert.*
import org.junit.Test

class PairOrderTest {
    private val a = CurrencyPair("USD", "PHP"); private val b = CurrencyPair("SAR", "PHP"); private val c = CurrencyPair("EUR", "USD")
    private val state = AppState(pairs = listOf(a, b, c))

    @Test fun `a pair can be put first`() = assertEquals(listOf(c, a, b), state.showFirst(c).pairs)

    @Test fun `a pair moves one place up or down and stops at the ends`() {
        assertEquals(listOf(b, a, c), state.movePair(b, -1).pairs)
        assertEquals(listOf(a, c, b), state.movePair(b, 1).pairs)
        assertEquals(state, state.movePair(a, -1))
        assertEquals(state, state.movePair(c, 1))
    }

    @Test fun `a pair can be turned round in its place`() =
        assertEquals(listOf(a, CurrencyPair("PHP", "SAR"), c), state.flipPair(b).pairs)

    @Test fun `turning a pair round never leaves it in the list twice`() {
        val both = AppState(pairs = listOf(b, a, b.inverse()))
        assertEquals(listOf(b.inverse(), a), both.flipPair(b).pairs)
    }

    @Test fun `a pair that is no longer in the list changes nothing`() {
        val gone = CurrencyPair("JPY", "KWD")
        assertEquals(state, state.showFirst(gone)); assertEquals(state, state.movePair(gone, 1)); assertEquals(state, state.flipPair(gone))
    }
}
