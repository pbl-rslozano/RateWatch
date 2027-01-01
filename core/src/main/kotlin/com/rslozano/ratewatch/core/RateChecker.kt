package com.rslozano.ratewatch.core

import kotlinx.serialization.Serializable
import java.io.IOException

@Serializable
data class AlertEvent(
    val pair: CurrencyPair, val kind: AlertKind, val value: Double, val windowDays: Int,
    val rate: Double, val changePercent: Double?, val at: Long,
)

@Serializable
data class Settings(val checkHours: Int = 3, val openExchangeRatesKey: String = "", val theme: String = "system")

@Serializable
data class AppState(
    val pairs: List<CurrencyPair> = listOf(CurrencyPair("USD", "PHP"), CurrencyPair("SAR", "PHP"), CurrencyPair("EUR", "USD")),
    val rules: List<AlertRule> = emptyList(),
    val events: List<AlertEvent> = emptyList(),
    val settings: Settings = Settings(),
    /** Kept apart by source, because rates from two sources must never be compared. */
    val histories: Map<String, List<RateTable>> = emptyMap(),
    /** Frankfurter's rates of a day long ago, by how many days back, for the 1 and 5 year comparisons. */
    val past: Map<Int, RateTable> = emptyMap(),
    val activeSource: String? = null,
    val lastSuccess: Long? = null,
    val lastError: String? = null,
) {
    val history: List<RateTable> get() = histories[activeSource].orEmpty()

    /**
     * History reaching back [days]. Beyond what is stored day by day this is just the two ends,
     * both from Frankfurter even when another source is active, so that sources are never mixed.
     */
    fun historyFor(days: Int): List<RateTable> =
        if (days <= LONGEST_WINDOW_DAYS) history
        else listOfNotNull(past[days], histories[Frankfurter.ID]?.lastOrNull())

    fun showFirst(pair: CurrencyPair) = if (pair in pairs) copy(pairs = listOf(pair) + (pairs - pair)) else this

    fun movePair(pair: CurrencyPair, by: Int): AppState {
        val from = pairs.indexOf(pair)
        val to = from + by
        if (from < 0 || to !in pairs.indices) return this
        return copy(pairs = pairs.toMutableList().apply { add(to, removeAt(from)) })
    }

    /** Shows the pair the other way round, in the same place. */
    fun flipPair(pair: CurrencyPair) = copy(pairs = pairs.map { if (it == pair) pair.inverse() else it }.distinct())
}

/** [update] must be atomic: the screen and the background check both change the state. */
interface StateStore {
    fun read(): AppState
    fun update(change: (AppState) -> AppState): AppState
}

/** Returns whether the notification could be shown. */
fun interface AlertNotifier { fun notify(firing: Firing): Boolean }

class RateChecker(
    /** Asked at every check, best source first, so a changed key is picked up. */
    private val sources: () -> List<RateSource>,
    private val store: StateStore,
    private val notifier: AlertNotifier,
    private val nowEpoch: () -> Long,
) {
    /** Fetches rates and sends any alerts that are due. Returns false when no source answered. */
    fun check(): Boolean {
        var error = "No rate source"
        for (source in sources()) {
            val latest = try { source.latest() } catch (e: IOException) { error = e.message ?: e.toString(); continue }
            val known = store.read().histories[source.id].orEmpty()
            val fetched = missingHistory(source, known, latest) + latest
            store.update { state -> applyRates(state, source.id, fetched) }
            return true
        }
        store.update { it.copy(lastError = error) }
        return false
    }

    private fun missingHistory(source: RateSource, known: List<RateTable>, latest: RateTable): List<RateTable> {
        val from = latest.asOf - KEEP_DAYS * SECONDS_PER_DAY
        val covered = known.isNotEmpty() && known.first().asOf <= latest.asOf - LONGEST_WINDOW_DAYS * SECONDS_PER_DAY
        val gap = known.isNotEmpty() && latest.asOf - known.last().asOf > SECONDS_PER_DAY
        if (covered && !gap) return emptyList()
        return try { source.history(from, (latest.perUsd.keys - "USD").toList()) } catch (_: IOException) { emptyList() }
    }

    private fun applyRates(state: AppState, source: String, fetched: List<RateTable>): AppState {
        val history = mergeHistory(state.histories[source].orEmpty(), fetched)
        val now = nowEpoch()
        val events = mutableListOf<AlertEvent>()
        val rules = state.rules.map { rule ->
            val (next, firing) = AlertEngine.evaluate(rule, history)
            when {
                firing == null -> next
                notifier.notify(firing) -> {
                    events += AlertEvent(rule.pair, rule.kind, rule.value, rule.windowDays, firing.rate, firing.changePercent, now)
                    next
                }
                else -> rule // not shown, so it stays due
            }
        }
        return state.copy(
            rules = rules, events = (events + state.events).take(100),
            histories = state.histories + (source to history),
            activeSource = source, lastSuccess = now, lastError = null,
        )
    }
}

const val LONGEST_WINDOW_DAYS = 30
private const val KEEP_DAYS = 40

/** Oldest first; newer tables replace same-moment ones; beyond two days only the last table of each day is kept. */
fun mergeHistory(known: List<RateTable>, fetched: List<RateTable>): List<RateTable> {
    val all = (known + fetched).associateBy { it.asOf }.values.sortedBy { it.asOf }
    val newest = all.lastOrNull()?.asOf ?: return all
    val (old, recent) = all.filter { it.asOf >= newest - KEEP_DAYS * SECONDS_PER_DAY }
        .partition { it.asOf < newest - 2 * SECONDS_PER_DAY }
    return old.associateBy { it.asOf / SECONDS_PER_DAY }.values + recent
}
