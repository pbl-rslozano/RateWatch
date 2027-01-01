package com.rslozano.ratewatch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rslozano.ratewatch.R
import com.rslozano.ratewatch.core.*
import com.rslozano.ratewatch.formatDate
import com.rslozano.ratewatch.formatPercent
import com.rslozano.ratewatch.rateWatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.abs

@Composable
fun StrengthScreen(state: AppState) {
    var days by rememberSaveable { mutableIntStateOf(7) }
    val currencies = (state.pairs.flatMap { listOf(it.base, it.quote) } + listOf("USD", "EUR", "GBP", "JPY")).distinct()
    val history = state.historyFor(days)
    val app = LocalContext.current.rateWatch
    var loading by remember { mutableStateOf(false) }
    if (days > LONGEST_WINDOW_DAYS) LaunchedEffect(days, state.histories[Frankfurter.ID]?.lastOrNull()?.asOf) {
        loading = true
        try { withContext(Dispatchers.IO) { app.loadPast(days) } } catch (_: IOException) { /* the notice below says so */ } finally { loading = false }
    }
    val scores = remember(history, currencies, days) { Strength.rank(history, currencies, days) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Choices(listOf(1, 7, 30, YEAR, FIVE_YEARS).map { it to daysLabel(it) }, days) { days = it }
        if (scores == null) { Notice(stringResource(when {
            loading -> R.string.checking; days > LONGEST_WINDOW_DAYS -> R.string.past_unavailable; else -> R.string.strength_waiting
        })); return@Column }
        Note(stringResource(R.string.strength_intro))
        val start = history.lastOrNull { it.asOf <= history.last().asOf - days * SECONDS_PER_DAY }
        if (start != null) Note(stringResource(R.string.period, formatDate(start.asOf), formatDate(history.last().asOf)))
        val largest = scores.maxOf { abs(it.averagePercent) }.coerceAtLeast(0.01)
        scores.forEach { StrengthBar(it, (abs(it.averagePercent) / largest).toFloat()) }
        Heading(stringResource(R.string.grid_title))
        Note(stringResource(R.string.grid_intro))
        PairGrid(history, scores.map { it.currency }, days)
    }
}

/** Bars grow from the middle: towards the end for a gain, towards the start for a loss. */
@Composable
private fun StrengthBar(score: StrengthScore, share: Float) {
    val gain = score.averagePercent >= 0
    val color = if (gain) LocalMoves.current.rise else LocalMoves.current.fall
    Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(score.currency, Modifier.width(52.dp), style = MaterialTheme.typography.titleSmall.merge(Figures))
        @Composable fun half(filled: Boolean, side: Alignment) = Box(Modifier.weight(1f).height(16.dp), side) {
            if (filled) Box(Modifier.fillMaxWidth(share.coerceAtLeast(.02f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(color))
        }
        half(!gain, Alignment.CenterEnd)
        VerticalDivider(Modifier.height(24.dp))
        half(gain, Alignment.CenterStart)
        Box(Modifier.width(76.dp), Alignment.CenterEnd) { ChangeText(score.averagePercent) }
    }
}

@Composable
private fun PairGrid(history: List<RateTable>, currencies: List<String>, days: Int) {
    val moves = LocalMoves.current
    val changes = remember(history, currencies, days) {
        currencies.map { row -> currencies.map { col -> if (row == col) null else Strength.change(history, CurrencyPair(row, col), days) } }
    }
    val largest = changes.flatten().filterNotNull().maxOfOrNull { abs(it) }?.coerceAtLeast(0.01) ?: return
    Row {
        Column { Cell(""); currencies.forEach { Cell(it) } }
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            Row { currencies.forEach { Cell(it) } }
            changes.forEach { row ->
                Row {
                    row.forEach { change ->
                        val tint = if ((change ?: 0.0) >= 0) moves.rise else moves.fall
                        Box(Modifier.padding(1.dp).size(58.dp, 38.dp).clip(RoundedCornerShape(3.dp))
                            .background(if (change == null) MaterialTheme.colorScheme.surfaceContainerHighest else tint.copy(alpha = (abs(change) / largest * .28).toFloat())),
                            Alignment.Center) {
                            if (change != null) Text(formatPercent(change, 1), style = MaterialTheme.typography.labelMedium.merge(Figures))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Cell(text: String) = Box(Modifier.padding(1.dp).size(58.dp, 38.dp), Alignment.Center) {
    Text(text, style = MaterialTheme.typography.labelLarge.merge(Figures))
}
