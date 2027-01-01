package com.rslozano.ratewatch

import com.rslozano.ratewatch.core.CURRENCIES
import com.rslozano.ratewatch.core.Http
import java.io.IOException
import java.time.LocalDate
import kotlin.math.sin

/** Answers in Frankfurter's documented format with invented rates that drift day by day. */
class FakeRates(private val today: LocalDate = LocalDate.now()) : Http {
    var down = false
    private val start = mapOf("USD" to 1.0, "EUR" to .85, "GBP" to .74, "JPY" to 156.0, "PHP" to 58.9, "SAR" to 3.75, "AED" to 3.6725, "KWD" to .307)

    fun rate(code: String, date: LocalDate): Double {
        val base = start[code] ?: (CURRENCIES.indexOf(code) + 1.0)
        if (code in listOf("USD", "SAR", "AED")) return base
        val n = CURRENCIES.indexOf(code)
        return base * (1 + .02 * sin(date.toEpochDay() / 9.0 + n) + .004 * sin(date.toEpochDay() * 1.7 + n))
    }

    override fun get(url: String): String {
        if (down) throw IOException("offline")
        if (!url.startsWith("https://api.frankfurter.dev/v2/rates?")) throw IOException("unexpected $url")
        val query = url.substringAfter('?').split("&").associate { it.substringBefore('=') to it.substringAfter('=') }
        val base = query.getValue("base")
        val quotes = query["quotes"]?.split(",") ?: CURRENCIES
        val from = query["from"]?.let(LocalDate::parse) ?: today
        return generateSequence(from) { it.plusDays(1) }.takeWhile { it <= (query["to"]?.let(LocalDate::parse) ?: today) }.flatMap { date ->
            quotes.map { """{"date":"$date","base":"$base","quote":"$it","rate":${rate(it, date) / rate(base, date)}}""" }
        }.joinToString(",", "[", "]")
    }
}
