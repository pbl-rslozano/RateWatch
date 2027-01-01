package com.rslozano.ratewatch.core

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class RateCheckerTest {
    private val day = SECONDS_PER_DAY
    private var state = AppState()
    private val store = object : StateStore {
        override fun update(change: (AppState) -> AppState): AppState { state = change(state); return state }
        override fun read() = state
    }
    private val sent = mutableListOf<Firing>()
    private var canNotify = true
    private val notifier = AlertNotifier { if (canNotify) sent += it; canNotify }

    private fun php(source: String, d: Long, rate: Double) = RateTable(source, d * day, mapOf("USD" to 1.0, "PHP" to rate))
    private class Fake(override val id: String, var table: RateTable?, val past: List<RateTable> = emptyList()) : RateSource {
        var historyCalls = 0
        override fun latest() = table ?: throw IOException("$id down")
        override fun history(fromEpoch: Long, currencies: List<String>): List<RateTable> { historyCalls++; return past }
    }
    private fun checker(vararg s: RateSource) = RateChecker({ s.toList() }, store, notifier, { 1000 * day })
    private fun rule(kind: AlertKind, v: Double, repeat: Boolean = false) = AlertRule("a", CurrencyPair("USD", "PHP"), kind, v, 1, repeat)

    @Test fun `a reached target sends one notification and is recorded`() {
        state = AppState(rules = listOf(rule(AlertKind.RISES_TO, 59.0)))
        val c = checker(Fake("a", php("a", 100, 59.5)))
        c.check(); c.check()
        assertEquals(1, sent.size)
        assertFalse(state.rules.single().enabled)
        assertEquals(59.5, state.events.single().rate, 0.0)
        assertEquals(1000 * day, state.lastSuccess)
    }

    @Test fun `an alert that could not be shown fires at the next check`() {
        state = AppState(rules = listOf(rule(AlertKind.RISES_TO, 59.0)))
        val c = checker(Fake("a", php("a", 100, 59.5)))
        canNotify = false; c.check()
        assertTrue(state.rules.single().enabled)
        assertTrue(state.events.isEmpty())
        canNotify = true; c.check()
        assertEquals(1, sent.size)
    }

    @Test fun `when the first source is down the next one is used`() {
        checker(Fake("a", null), Fake("b", php("b", 100, 59.0))).check()
        assertEquals("b", state.activeSource)
        assertNull(state.lastError)
    }

    @Test fun `switching source never looks like a price move`() {
        state = AppState(rules = listOf(rule(AlertKind.MOVES_PERCENT, 1.0)))
        val a = Fake("a", php("a", 100, 50.0)); val b = Fake("b", php("b", 101, 55.0))
        val c = checker(a, b)
        c.check(); a.table = null; c.check()
        assertTrue(sent.isEmpty())
    }

    @Test fun `when every source is down the old rates stay and the problem is shown`() {
        val a = Fake("a", php("a", 100, 59.0)); val c = checker(a)
        c.check(); a.table = null
        assertFalse(c.check())
        assertEquals("a down", state.lastError)
        assertEquals(59.0, state.history.last().rate(CurrencyPair("USD", "PHP"))!!, 0.0)
    }

    @Test fun `history is filled in once so percent alerts work from the first day`() {
        state = AppState(rules = listOf(rule(AlertKind.UP_PERCENT, 2.0)))
        val a = Fake("a", php("a", 100, 51.5), (60L..99L).map { php("a", it, 50.0) })
        val c = checker(a)
        c.check(); c.check()
        assertEquals(1, sent.size)
        assertEquals(1, a.historyCalls)
    }

    @Test fun `a history failure does not stop target alerts`() {
        state = AppState(rules = listOf(rule(AlertKind.RISES_TO, 59.0)))
        val a = object : RateSource {
            override val id = "a"
            override fun latest() = php("a", 100, 60.0)
            override fun history(fromEpoch: Long, currencies: List<String>): List<RateTable> = throw IOException("busy")
        }
        assertTrue(checker(a).check())
        assertEquals(1, sent.size)
    }

    @Test fun `hourly rates older than two days are thinned to one a day and old ones dropped`() {
        val tables = (0 until 60 * 24).map { RateTable("a", 100 * day + it * 3600L, mapOf("USD" to 1.0)) }
        val kept = mergeHistory(emptyList(), tables)
        assertTrue("${kept.size}", kept.size in 80..95)
        assertEquals(tables.last(), kept.last())
        assertTrue(kept.first().asOf >= kept.last().asOf - 41 * day)
    }

    @Test fun `a revised rate for the same moment replaces the earlier one`() {
        val kept = mergeHistory(listOf(php("a", 100, 59.0)), listOf(php("a", 100, 59.1)))
        assertEquals(59.1, kept.single().perUsd["PHP"]!!, 0.0)
    }
}
