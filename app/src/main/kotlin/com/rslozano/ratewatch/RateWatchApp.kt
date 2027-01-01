package com.rslozano.ratewatch

import android.app.Application
import android.content.Context
import androidx.work.Configuration
import com.rslozano.ratewatch.core.ExchangeRateApi
import com.rslozano.ratewatch.core.Frankfurter
import com.rslozano.ratewatch.core.Http
import com.rslozano.ratewatch.core.OpenExchangeRates
import com.rslozano.ratewatch.core.RateChecker
import com.rslozano.ratewatch.core.RateSourceException
import com.rslozano.ratewatch.core.SECONDS_PER_DAY
import java.net.HttpURLConnection
import java.net.URL

class RateWatchApp : Application(), Configuration.Provider {
    override val workManagerConfiguration = Configuration.Builder().build()

    /** Replaced in tests. */
    var http = Http(::httpGet)

    val store by lazy { FileStateStore(filesDir.resolve("state.json")) }
    val notifications by lazy { Notifications(this) }
    val frankfurter by lazy { Frankfurter { http.get(it) } }
    val checker by lazy {
        RateChecker(
            sources = {
                val fetch = Http { http.get(it) }
                val key = store.read().settings.openExchangeRatesKey
                listOfNotNull(key.takeIf { it.isNotBlank() }?.let { OpenExchangeRates(fetch, it) }, frankfurter, ExchangeRateApi(fetch))
            },
            store = store,
            notifier = { notifications.show(it) },
            nowEpoch = { System.currentTimeMillis() / 1000 },
        )
    }

    /** Fetches the rates of [days] ago when they are missing or no longer the right day. */
    fun loadPast(days: Int) {
        val latest = store.read().histories[Frankfurter.ID]?.lastOrNull() ?: return
        val target = latest.asOf - days * SECONDS_PER_DAY
        val saved = store.read().past[days]
        if (saved != null && saved.asOf <= target && saved.asOf > target - 2 * SECONDS_PER_DAY) return
        val table = frankfurter.tableAt(target, (latest.perUsd.keys - "USD").toList()) ?: return
        store.update { it.copy(past = it.past + (days to table)) }
    }

    override fun onCreate() {
        super.onCreate()
        notifications.createChannels()
        // At every start, so checks resume after the app was force stopped.
        RateCheckWorker.schedule(this, store.read().settings.checkHours)
    }
}

val Context.rateWatch get() = applicationContext as RateWatchApp

private fun httpGet(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 15_000
    connection.readTimeout = 20_000
    connection.setRequestProperty("Accept", "application/json")
    try {
        // Only the host is named: the address can hold the user's key.
        if (connection.responseCode != 200) throw RateSourceException("${connection.url.host}: HTTP ${connection.responseCode}")
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}
