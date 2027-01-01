package com.rslozano.ratewatch.core

import com.rslozano.ratewatch.core.AlertKind.*
import org.junit.Assert.*
import org.junit.Test

class AlertEngineTest {
    private val day = 86_400L

    /** Daily USD/PHP rates, one per day starting at day 100. */
    private fun php(vararg rates: Double, source: String = "s") =
        rates.mapIndexed { i, r -> RateTable(source, (100 + i) * day, mapOf("USD" to 1.0, "PHP" to r)) }

    private fun rule(kind: AlertKind, value: Double, days: Int = 1, repeat: Boolean = false) =
        AlertRule("a", CurrencyPair("USD", "PHP"), kind, value, days, repeat)

    @Test fun `rise target fires when the rate reaches it exactly`() {
        val d = AlertEngine.evaluate(rule(RISES_TO, 60.0), php(59.0, 60.0))
        assertEquals(60.0, d.firing!!.rate, 0.0)
    }

    @Test fun `rise target stays quiet below it`() {
        assertNull(AlertEngine.evaluate(rule(RISES_TO, 60.0), php(59.0, 59.99)).firing)
    }

    @Test fun `fall target fires at or below it and not above`() {
        assertNotNull(AlertEngine.evaluate(rule(FALLS_TO, 58.0), php(59.0, 57.5)).firing)
        assertNull(AlertEngine.evaluate(rule(FALLS_TO, 58.0), php(59.0, 58.01)).firing)
    }

    @Test fun `a one time alert switches itself off after firing`() {
        val after = AlertEngine.evaluate(rule(RISES_TO, 60.0), php(61.0)).rule
        assertFalse(after.enabled)
        assertNull(AlertEngine.evaluate(after, php(61.0, 62.0)).firing)
    }

    @Test fun `a repeating target does not fire again while the rate hovers at the target`() {
        var r = AlertEngine.evaluate(rule(RISES_TO, 60.0, repeat = true), php(60.0)).rule
        for (rate in listOf(60.1, 59.95, 60.02, 59.9, 60.3)) {
            val d = AlertEngine.evaluate(r, php(rate))
            assertNull("fired again at $rate", d.firing)
            r = d.rule
        }
    }

    @Test fun `a repeating target fires again after the rate has clearly moved back`() {
        val fired = AlertEngine.evaluate(rule(RISES_TO, 60.0, repeat = true), php(60.0)).rule
        val rearmed = AlertEngine.evaluate(fired, php(59.8)).rule   // 0.25% below 60 is 59.85
        assertNotNull(AlertEngine.evaluate(rearmed, php(60.0)).firing)
    }

    @Test fun `percent rise compares with the rate one window ago`() {
        val d = AlertEngine.evaluate(rule(UP_PERCENT, 2.0), php(50.0, 51.0))
        assertEquals(50.0, d.firing!!.reference!!.rate, 0.0)
        assertEquals(2.0, d.firing!!.changePercent!!, 1e-9)
    }

    @Test fun `percent alerts follow their own direction`() {
        assertNull(AlertEngine.evaluate(rule(UP_PERCENT, 2.0), php(50.0, 48.0)).firing)
        assertNotNull(AlertEngine.evaluate(rule(DOWN_PERCENT, 2.0), php(50.0, 48.0)).firing)
        assertNull(AlertEngine.evaluate(rule(DOWN_PERCENT, 2.0), php(50.0, 52.0)).firing)
        assertNotNull(AlertEngine.evaluate(rule(MOVES_PERCENT, 2.0), php(50.0, 52.0)).firing)
        assertNotNull(AlertEngine.evaluate(rule(MOVES_PERCENT, 2.0), php(50.0, 48.0)).firing)
    }

    @Test fun `a slow slide over a week is caught by a seven day window`() {
        val slide = php(50.0, 49.8, 49.6, 49.4, 49.2, 49.0, 48.8, 48.5)
        assertNull(AlertEngine.evaluate(rule(DOWN_PERCENT, 3.0, days = 1), slide).firing)
        assertNotNull(AlertEngine.evaluate(rule(DOWN_PERCENT, 3.0, days = 7), slide).firing)
    }

    @Test fun `over a weekend the last rate before the window is used`() {
        val friday = RateTable("s", 100 * day, mapOf("USD" to 1.0, "PHP" to 50.0))
        val monday = RateTable("s", 103 * day, mapOf("USD" to 1.0, "PHP" to 51.5))
        assertEquals(50.0, AlertEngine.evaluate(rule(UP_PERCENT, 2.0), listOf(friday, monday)).firing!!.reference!!.rate, 0.0)
    }

    @Test fun `without enough history a percent alert waits`() {
        assertNull(AlertEngine.evaluate(rule(UP_PERCENT, 1.0, days = 7), php(50.0, 60.0)).firing)
    }

    @Test fun `a repeating percent alert measures the next move from where it last fired`() {
        val fired = AlertEngine.evaluate(rule(UP_PERCENT, 2.0, days = 7, repeat = true),
            php(50.0, 50.0, 50.0, 50.0, 50.0, 50.0, 50.0, 51.0)).rule
        // Still 2.4% above a week ago, but only 0.4% above the last alert.
        assertNull(AlertEngine.evaluate(fired, php(50.0, 50.0, 50.0, 50.0, 50.0, 50.0, 50.0, 51.0, 51.2)).firing)
        val again = AlertEngine.evaluate(fired, php(50.0, 50.0, 50.0, 50.0, 50.0, 50.0, 50.0, 51.0, 52.1))
        assertEquals(51.0, again.firing!!.reference!!.rate, 0.0)
    }

    @Test fun `a last alert from another source is not used as the starting point`() {
        val fired = AlertEngine.evaluate(rule(UP_PERCENT, 2.0, repeat = true), php(50.0, 51.0)).rule
        val other = php(50.0, 50.0, 51.5, source = "other")
        assertEquals(50.0, AlertEngine.evaluate(fired, other).firing!!.reference!!.rate, 0.0)
    }
}
