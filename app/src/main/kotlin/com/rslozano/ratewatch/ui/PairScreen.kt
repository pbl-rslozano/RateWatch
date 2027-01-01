package com.rslozano.ratewatch.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.rslozano.ratewatch.*
import com.rslozano.ratewatch.R
import com.rslozano.ratewatch.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

private sealed interface Chart {
    data object Loading : Chart
    data object Failed : Chart
    data class Ready(val points: List<RatePoint>) : Chart
}

@Composable
fun PairScreen(state: AppState, pair: CurrencyPair, actions: Actions, addAlert: () -> Unit, reopen: (CurrencyPair) -> Unit, close: () -> Unit) {
    var days by rememberSaveable { mutableIntStateOf(30) }
    val app = LocalContext.current.rateWatch
    val chart by produceState<Chart>(Chart.Loading, pair, days) {
        value = Chart.Loading
        val from = System.currentTimeMillis() / 1000 - days * SECONDS_PER_DAY
        val points = withContext(Dispatchers.IO) {
            try { app.frankfurter.pairHistory(pair, from) } catch (_: IOException) {
                // Offline: draw what was saved, but only if it covers the period asked for.
                val saved = app.store.read().history
                if (saved.isNotEmpty() && saved.first().asOf <= from + 3 * SECONDS_PER_DAY)
                    saved.filter { it.asOf >= from }.mapNotNull { t -> t.rate(pair)?.let { RatePoint(t.asOf, it) } }
                else emptyList()
            }
        }
        value = if (points.size < 2) Chart.Failed else Chart.Ready(points)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val rate = state.history.lastOrNull()?.rate(pair)
        if (rate != null) {
            Text(quote(pair, rate), style = MaterialTheme.typography.headlineSmall.merge(Figures))
            Note(quote(pair.inverse(), 1 / rate))
        }
        Choices(listOf(7, 30, 90, YEAR, FIVE_YEARS).map { it to daysLabel(it) }, days) { days = it }
        when (val c = chart) {
            Chart.Loading -> Box(Modifier.fillMaxWidth().height(220.dp), Alignment.Center) { CircularProgressIndicator() }
            Chart.Failed -> Box(Modifier.fillMaxWidth().height(220.dp), Alignment.Center) { Note(stringResource(R.string.chart_unavailable)) }
            is Chart.Ready -> { LineChart(pair, c.points); ChartFacts(c.points) }
        }
        Button(addAlert, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.add_alert)) }
        OutlinedButton({ actions.change { it.flipPair(pair) }; reopen(pair.inverse()) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Icon(painterResource(R.drawable.ic_swap), null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.show_as, pair.inverse().toString()))
        }
        if (state.pairs.firstOrNull() != pair) OutlinedButton({ actions.change { it.showFirst(pair) } }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.show_first))
        }
        TextButton({ actions.change { s -> s.copy(pairs = s.pairs - pair) }; close() }, Modifier.align(Alignment.CenterHorizontally)) {
            Icon(painterResource(R.drawable.ic_delete), null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.remove_pair))
        }
    }
}

@Composable
private fun LineChart(pair: CurrencyPair, points: List<RatePoint>) {
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val low = points.minOf { it.rate }
    val high = points.maxOf { it.rate }
    val description = stringResource(R.string.chart_description, pair.toString(), formatDate(points.first().asOf), formatDate(points.last().asOf))
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { // time always runs left to right
        Column {
            Canvas(Modifier.fillMaxWidth().height(200.dp).semantics { contentDescription = description }) {
                val inset = 6.dp.toPx()
                val start = points.first().asOf
                val span = (points.last().asOf - start).coerceAtLeast(1).toFloat()
                // A flat line belongs in the middle rather than at the edge.
                val range = (high - low).takeIf { it > 0 }
                fun x(p: RatePoint) = (p.asOf - start) / span * (size.width - 2 * inset) + inset
                fun y(p: RatePoint) = if (range == null) size.height / 2 else (inset + (high - p.rate) / range * (size.height - 2 * inset)).toFloat()
                for (i in 0..2) { val gy = inset + i * (size.height - 2 * inset) / 2; drawLine(grid, Offset(0f, gy), Offset(size.width, gy), 1.dp.toPx()) }
                val path = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(x(p), y(p)) else lineTo(x(p), y(p)) } }
                val area = Path().apply { addPath(path); lineTo(x(points.last()), size.height); lineTo(x(points.first()), size.height); close() }
                drawPath(area, Brush.verticalGradient(listOf(line.copy(alpha = .22f), line.copy(alpha = 0f))))
                drawPath(path, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCircle(line, 4.dp.toPx(), Offset(x(points.last()), y(points.last())))
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Note(formatDate(points.first().asOf)); Note(formatDate(points.last().asOf)) }
        }
    }
}

@Composable
private fun ChartFacts(points: List<RatePoint>) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        @Composable fun fact(label: Int, value: @Composable () -> Unit) = Column { Note(stringResource(label)); value() }
        val style = MaterialTheme.typography.titleMedium
        fact(R.string.low) { Text(formatRate(points.minOf { it.rate }), style = style.merge(Figures)) }
        fact(R.string.high) { Text(formatRate(points.maxOf { it.rate }), style = style.merge(Figures)) }
        fact(R.string.change) { ChangeText(percentChange(points.first().rate, points.last().rate), style) }
    }
}
