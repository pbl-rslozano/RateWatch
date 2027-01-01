package com.rslozano.ratewatch.core

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
enum class AlertKind(val isTarget: Boolean) {
    RISES_TO(true), FALLS_TO(true), UP_PERCENT(false), DOWN_PERCENT(false), MOVES_PERCENT(false)
}

@Serializable
data class AlertRule(
    val id: String,
    val pair: CurrencyPair,
    val kind: AlertKind,
    /** A rate for target alerts, a percentage for the others. */
    val value: Double,
    val windowDays: Int = 1,
    val repeat: Boolean = false,
    val enabled: Boolean = true,
    /** False after a repeating target alert fires, until the rate has clearly moved back. */
    val armed: Boolean = true,
    /** The rate a percent alert last fired at; the next move is measured from here. */
    val lastFired: Reference? = null,
)

@Serializable
data class Reference(val source: String, val asOf: Long, val rate: Double)

/** [reference] is the earlier rate a percent alert was measured from; null for target alerts. */
data class Firing(val rule: AlertRule, val rate: Double, val reference: Reference? = null) {
    val changePercent get() = reference?.let { percentChange(it.rate, rate) }
}

fun percentChange(from: Double, to: Double) = (to - from) / from * 100

/** [rule] is what to store next: updated as fired when [firing] is set, otherwise possibly re-armed. */
data class Decision(val rule: AlertRule, val firing: Firing?)

object AlertEngine {
    /** How far, as a fraction, the rate must retreat past the target before a repeating alert re-arms. */
    const val REARM_MARGIN = 0.0025

    /** [history] is oldest first and from a single source; its last entry is the current rate. */
    fun evaluate(rule: AlertRule, history: List<RateTable>): Decision {
        val rate = history.lastOrNull()?.rate(rule.pair)
        if (!rule.enabled || rate == null) return Decision(rule, null)
        return if (rule.kind.isTarget) evaluateTarget(rule, rate) else evaluatePercent(rule, history, rate)
    }

    private fun evaluateTarget(rule: AlertRule, rate: Double): Decision {
        val rising = rule.kind == AlertKind.RISES_TO
        if (!rule.armed) {
            val retreated = if (rising) rate <= rule.value * (1 - REARM_MARGIN) else rate >= rule.value * (1 + REARM_MARGIN)
            return Decision(rule.copy(armed = retreated), null)
        }
        val reached = if (rising) rate >= rule.value else rate <= rule.value
        if (!reached) return Decision(rule, null)
        return Decision(rule.copy(enabled = rule.repeat, armed = !rule.repeat), Firing(rule, rate))
    }

    private fun evaluatePercent(rule: AlertRule, history: List<RateTable>, rate: Double): Decision {
        val now = history.last()
        val windowStart = now.asOf - rule.windowDays * SECONDS_PER_DAY
        val start = history.lastOrNull { it.asOf <= windowStart && it.rate(rule.pair) != null }
            ?.let { Reference(it.source, it.asOf, it.rate(rule.pair)!!) }
        val reference = rule.lastFired?.takeIf { it.source == now.source && it.asOf > windowStart }
            ?: start ?: return Decision(rule, null)
        val change = percentChange(reference.rate, rate)
        val threshold = rule.value - ROUNDING
        val moved = when (rule.kind) {
            AlertKind.UP_PERCENT -> change >= threshold
            AlertKind.DOWN_PERCENT -> change <= -threshold
            else -> abs(change) >= threshold
        }
        if (!moved) return Decision(rule, null)
        val fired = rule.copy(enabled = rule.repeat, lastFired = Reference(now.source, now.asOf, rate))
        return Decision(fired, Firing(rule, rate, reference))
    }

    /** So that 50 to 51 counts as 2% despite floating point. */
    private const val ROUNDING = 1e-9
}

const val SECONDS_PER_DAY = 86_400L
