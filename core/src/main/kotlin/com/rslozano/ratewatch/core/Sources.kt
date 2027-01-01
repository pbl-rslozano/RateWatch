package com.rslozano.ratewatch.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.IOException
import java.time.LocalDate

/** Fetches a URL as text; throws [IOException] when it cannot. */
fun interface Http { fun get(url: String): String }

class RateSourceException(message: String, cause: Throwable? = null) : IOException(message, cause)

interface RateSource {
    val id: String
    fun latest(): RateTable
    /** Daily tables since [fromEpoch], oldest first; empty when the source has no history. */
    fun history(fromEpoch: Long, currencies: List<String>): List<RateTable> = emptyList()
}

data class RatePoint(val asOf: Long, val rate: Double)

class Frankfurter(private val http: Http) : RateSource {
    override val id = ID

    override fun latest(): RateTable {
        val rows = rows("base=USD").filter { it.quote in CURRENCIES }
        val newest = rows.maxOfOrNull { it.asOf } ?: throw RateSourceException("No rates in the answer")
        val fresh = rows.filter { it.asOf >= newest - STALE_DAYS * SECONDS_PER_DAY }
        return RateTable(id, newest, fresh.associate { it.quote to it.rate } + ("USD" to 1.0))
    }

    override fun history(fromEpoch: Long, currencies: List<String>) = tables(currencies, "from=${isoDate(fromEpoch)}")

    /** The rates as they stood on a past day, or null if there were none. */
    fun tableAt(epoch: Long, currencies: List<String>): RateTable? =
        tables(currencies, "from=${isoDate(epoch - 10 * SECONDS_PER_DAY)}&to=${isoDate(epoch)}").lastOrNull()

    private fun tables(currencies: List<String>, period: String): List<RateTable> {
        val rates = mutableMapOf("USD" to 1.0)
        return rows("base=USD&quotes=${currencies.joinToString(",")}&$period")
            .groupBy { it.asOf }.toSortedMap().map { (asOf, rows) ->
                rows.forEach { rates[it.quote] = it.rate }
                RateTable(id, asOf, rates.toMap())
            }
    }

    fun pairHistory(pair: CurrencyPair, fromEpoch: Long): List<RatePoint> =
        rows("base=${pair.base}&quotes=${pair.quote}&from=${isoDate(fromEpoch)}")
            .filter { it.quote == pair.quote }.sortedBy { it.asOf }.map { RatePoint(it.asOf, it.rate) }

    private class Row(val asOf: Long, val quote: String, val rate: Double)

    private fun rows(query: String) = parse(http.get("https://api.frankfurter.dev/v2/rates?$query")) { json ->
        json.jsonArray.map { it.jsonObject }.map {
            Row(LocalDate.parse(it.text("date")).toEpochDay() * SECONDS_PER_DAY, it.text("quote"), it.getValue("rate").jsonPrimitive.double)
        }
    }

    private fun isoDate(epoch: Long) = LocalDate.ofEpochDay(epoch / SECONDS_PER_DAY).toString()

    companion object {
        const val ID = "frankfurter"
        private const val STALE_DAYS = 7
    }
}

class ExchangeRateApi(private val http: Http) : RateSource {
    override val id = ID
    override fun latest() = parse(http.get("https://open.er-api.com/v6/latest/USD")) { json ->
        val body = json.jsonObject
        if (body.text("result") != "success") throw RateSourceException("ExchangeRate-API: ${body["error-type"]}")
        RateTable(id, body.getValue("time_last_update_unix").jsonPrimitive.long, body.rates())
    }

    companion object { const val ID = "exchangerate-api" }
}

class OpenExchangeRates(private val http: Http, private val key: String) : RateSource {
    override val id = ID
    override fun latest() = parse(http.get("https://openexchangerates.org/api/latest.json?app_id=$key")) { json ->
        RateTable(id, json.jsonObject.getValue("timestamp").jsonPrimitive.long, json.jsonObject.rates())
    }

    companion object { const val ID = "openexchangerates" }
}

private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content

private fun JsonObject.rates() = getValue("rates").jsonObject
    .filterKeys { it in CURRENCIES }.mapValues { it.value.jsonPrimitive.double } + ("USD" to 1.0)

private fun <T> parse(body: String, read: (JsonElement) -> T): T = try {
    read(Json.parseToJsonElement(body))
} catch (e: RateSourceException) {
    throw e
} catch (e: RuntimeException) { // malformed JSON, missing fields, bad numbers and dates
    throw RateSourceException("The rate service sent an unexpected answer", e)
}
