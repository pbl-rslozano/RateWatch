package com.rslozano.ratewatch.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rslozano.ratewatch.R
import com.rslozano.ratewatch.core.*
import com.rslozano.ratewatch.formatDate
import com.rslozano.ratewatch.formatTime
import com.rslozano.ratewatch.quote

@Composable
fun WatchScreen(state: AppState, checking: Boolean, actions: Actions, open: (CurrencyPair) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val drag = rememberPairDrag(state.pairs) { order ->
        actions.change { s -> s.copy(pairs = order.filter { it in s.pairs } + (s.pairs - order.toSet())) }
    }
    LazyColumn(Modifier.fillMaxSize(), drag.list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val error = state.lastError
        if (state.history.isEmpty()) item { Notice(stringResource(if (checking) R.string.checking else R.string.no_rates_yet)) }
        else if (error != null && !checking) item { Notice(stringResource(R.string.check_failed, error)) }
        else if (!checking && isOverdue(state)) item {
            Notice(stringResource(R.string.check_overdue), stringResource(R.string.battery_settings)) {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
        items(drag.order, key = { it.toString() }) { pair ->
            val held = drag.isHeld(pair)
            PairCard(state, pair, held, actions, drag.handle(pair).then(if (held) Modifier else Modifier.animateItem())) { if (!drag.holding) open(pair) }
        }
        if (state.pairs.size > 1) item { Note(stringResource(R.string.drag_hint)) }
        item {
            OutlinedButton({ adding = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(painterResource(R.drawable.ic_add), null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.add_pair))
            }
        }
        item { RateFooter(state) }
    }
    if (adding) AddPairDialog({ adding = false }) { pair ->
        adding = false
        actions.change { if (pair in it.pairs) it else it.copy(pairs = it.pairs + pair) }
    }
}

/** Android has held back the checks for much longer than the chosen interval. */
fun isOverdue(state: AppState, now: Long = System.currentTimeMillis() / 1000) =
    state.lastSuccess?.let { now - it > maxOf(24, state.settings.checkHours * 3) * 3600L } ?: false

@Composable
private fun PairCard(state: AppState, pair: CurrencyPair, held: Boolean, actions: Actions, modifier: Modifier, open: () -> Unit) {
    // The same reordering for people who use a screen reader and cannot drag.
    val up = stringResource(R.string.move_up)
    val down = stringResource(R.string.move_down)
    val moves = Modifier.semantics {
        customActions = listOf(
            CustomAccessibilityAction(up) { actions.change { it.movePair(pair, -1) }; true },
            CustomAccessibilityAction(down) { actions.change { it.movePair(pair, 1) }; true })
    }
    val rate = state.history.lastOrNull()?.rate(pair)
    Card(open, modifier.then(moves), colors = CardDefaults.cardColors(if (held) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(if (held) 8.dp else 0.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(pair.toString(), style = MaterialTheme.typography.titleMedium.copy(fontFamily = Grotesk))
                Text(currencyName(pair.base), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (rate != null) Note(quote(pair.inverse(), 1 / rate))
            }
            Column(horizontalAlignment = Alignment.End) {
                if (rate == null) Note(stringResource(R.string.no_rate))
                else {
                    Text(formatRate(rate), style = MaterialTheme.typography.headlineSmall.merge(Figures))
                    ChangeText(Strength.change(state.history, pair, 1), template = R.string.one_day)
                }
            }
        }
    }
}

@Composable
private fun RateFooter(state: AppState) {
    val latest = state.history.lastOrNull()
    val links = LocalUriHandler.current
    Column(Modifier.padding(top = 4.dp)) {
        if (latest != null) Note(stringResource(R.string.rates_from, sourceName(latest.source), formatDate(latest.asOf), formatTime(state.lastSuccess ?: 0)))
        if (latest?.source == ExchangeRateApi.ID) TextButton({ links.openUri("https://www.exchangerate-api.com") }, contentPadding = PaddingValues(0.dp)) {
            Text(stringResource(R.string.er_credit))
        }
        Note(stringResource(R.string.disclaimer))
    }
}

fun sourceName(id: String) = when (id) {
    Frankfurter.ID -> "Frankfurter"; ExchangeRateApi.ID -> "ExchangeRate-API"; OpenExchangeRates.ID -> "Open Exchange Rates"; else -> id
}

@Composable
private fun AddPairDialog(close: () -> Unit, add: (CurrencyPair) -> Unit) {
    var pair by remember { mutableStateOf(CurrencyPair("SAR", "PHP")) }
    AlertDialog(close, title = { Text(stringResource(R.string.add_pair)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PairFields(pair) { pair = it }
                if (pair.base == pair.quote) Note(stringResource(R.string.same_currency))
            }
        },
        confirmButton = { TextButton({ add(pair) }, enabled = pair.base != pair.quote) { Text(stringResource(R.string.add_pair)) } },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } })
}

@Composable
fun PairFields(pair: CurrencyPair, change: (CurrencyPair) -> Unit) {
    CurrencyField(stringResource(R.string.base_currency), pair.base, Modifier.fillMaxWidth()) { change(pair.copy(base = it)) }
    CurrencyField(stringResource(R.string.quote_currency), pair.quote, Modifier.fillMaxWidth()) { change(pair.copy(quote = it)) }
    TextButton({ change(pair.inverse()) }) {
        Icon(painterResource(R.drawable.ic_swap), null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.swap))
    }
}
