package com.rslozano.ratewatch.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** JSON shapes are taken from each service's documentation. */
class SourcesTest {
    private val urls = mutableListOf<String>()
    private fun http(body: String) = Http { urls += it; body }
    private fun day(s: String) = LocalDate.parse(s).toEpochDay() * SECONDS_PER_DAY

    @Test fun `frankfurter latest becomes one table dated by its newest row`() {
        val table = Frankfurter(http("""[
            {"date":"2026-12-30","base":"USD","quote":"EUR","rate":0.85},
            {"date":"2026-12-29","base":"USD","quote":"PHP","rate":58.9},
            {"date":"2026-12-30","base":"USD","quote":"USD","rate":1.0}]""")).latest()
        assertEquals(day("2026-12-30"), table.asOf)
        assertEquals(58.9, table.perUsd["PHP"]!!, 0.0)
        assertEquals(1.0, table.perUsd["USD"]!!, 0.0)
        assertEquals("https://api.frankfurter.dev/v2/rates?base=USD", urls.single())
    }

    @Test fun `a rate more than a week older than the rest is dropped as stale`() {
        val table = Frankfurter(http("""[
            {"date":"2026-12-30","base":"USD","quote":"EUR","rate":0.85},
            {"date":"2026-12-18","base":"USD","quote":"PHP","rate":58.9}]""")).latest()
        assertNull(table.perUsd["PHP"])
    }

    @Test fun `frankfurter history gives a table per day and carries a missing currency forward`() {
        val tables = Frankfurter(http("""[
            {"date":"2024-01-02","base":"USD","quote":"EUR","rate":0.91},
            {"date":"2024-01-02","base":"USD","quote":"PHP","rate":55.6},
            {"date":"2024-01-03","base":"USD","quote":"PHP","rate":55.7}]""")).history(day("2024-01-02"), listOf("EUR", "PHP"))
        assertEquals(listOf(day("2024-01-02"), day("2024-01-03")), tables.map { it.asOf })
        assertEquals(0.91, tables[1].perUsd["EUR"]!!, 0.0)
        assertTrue(urls.single().endsWith("?base=USD&quotes=EUR,PHP&from=2024-01-02"))
    }

    @Test fun `rates of a past day use the newest earlier rate for each currency`() {
        val table = Frankfurter(http("""[
            {"date":"2021-12-29","base":"USD","quote":"EUR","rate":0.88},
            {"date":"2021-12-29","base":"USD","quote":"PHP","rate":50.9},
            {"date":"2021-12-31","base":"USD","quote":"PHP","rate":51.0}]""")).tableAt(day("2021-12-31"), listOf("EUR", "PHP"))!!
        assertEquals(day("2021-12-31"), table.asOf)
        assertEquals(0.88, table.perUsd["EUR"]!!, 0.0)
        assertEquals(51.0, table.perUsd["PHP"]!!, 0.0)
        assertTrue(urls.single().endsWith("&from=2021-12-21&to=2021-12-31"))
    }

    @Test fun `exchangerate-api latest is read, with whole number rates`() {
        val table = ExchangeRateApi(http("""{"result":"success","time_last_update_unix":1585872397,
            "base_code":"USD","rates":{"USD":1,"AED":3.67,"EUR":0.919}}""")).latest()
        assertEquals(1585872397L, table.asOf)
        assertEquals(3.67, table.perUsd["AED"]!!, 0.0)
    }

    @Test fun `exchangerate-api error is reported, not read as rates`() {
        val e = assertThrows(RateSourceException::class.java) {
            ExchangeRateApi(http("""{"result":"error","error-type":"unsupported-code"}""")).latest()
        }
        assertTrue(e.message!!.contains("unsupported-code"))
    }

    @Test fun `open exchange rates uses the owner's key`() {
        val table = OpenExchangeRates(http("""{"timestamp":1798700400,"base":"USD","rates":{"PHP":58.9}}"""), "k1").latest()
        assertEquals(1798700400L, table.asOf)
        assertEquals("https://openexchangerates.org/api/latest.json?app_id=k1", urls.single())
    }

    @Test fun `an answer that is not rates is an error`() {
        for (body in listOf("<html>Sign in to Wi-Fi</html>", "[]", "{}", """[{"date":"2026-12-30"}]"""))
            assertThrows(body, RateSourceException::class.java) { Frankfurter(http(body)).latest() }
    }
}
