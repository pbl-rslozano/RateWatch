package com.rslozano.ratewatch.core

import org.junit.Assert.*
import org.junit.Test

class PairRateTest {
    private val table = RateTable("test", 0, mapOf("USD" to 1.0, "SAR" to 3.75, "PHP" to 60.0, "EUR" to 0.8))

    @Test fun `a pair rate is worked out from one dollar table`() {
        assertEquals(16.0, table.rate(CurrencyPair("SAR", "PHP"))!!, 1e-9)
        assertEquals(1.25, table.rate(CurrencyPair("EUR", "USD"))!!, 1e-9)
    }

    @Test fun `a currency missing from the table gives no rate`() {
        assertNull(table.rate(CurrencyPair("USD", "XXX")))
    }
}
