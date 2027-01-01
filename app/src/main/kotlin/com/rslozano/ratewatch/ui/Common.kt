package com.rslozano.ratewatch.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.rslozano.ratewatch.R
import com.rslozano.ratewatch.core.CURRENCIES
import com.rslozano.ratewatch.formatPercent
import java.util.Currency

@Composable
fun ChangeText(percent: Double?, style: TextStyle = MaterialTheme.typography.bodyMedium, template: Int? = null) {
    if (percent == null) return
    val moves = LocalMoves.current
    val number = formatPercent(percent)
    Text(if (template == null) number else stringResource(template, number), style = style.merge(Figures), color = when {
        percent >= 0.005 -> moves.rise
        percent <= -0.005 -> moves.fall
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    })
}

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(top = 20.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium.copy(fontFamily = Grotesk))

@Composable
fun Note(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** A problem the user can act on. */
@Composable
fun Notice(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = if (action == null) 12.dp else 4.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            if (action != null) TextButton(onAction, Modifier.align(Alignment.End)) { Text(action) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choices(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) -> FilterChip(selected == value, { onSelect(value) }, { Text(label) }) }
    }
}

const val YEAR = 365
const val FIVE_YEARS = 1826 // with a leap day

@Composable
fun daysLabel(days: Int) = stringResource(when (days) {
    1 -> R.string.days_1; 7 -> R.string.days_7; 30 -> R.string.days_30; 90 -> R.string.days_90; YEAR -> R.string.days_365; else -> R.string.years_5
})

@Composable
fun currencyName(code: String): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(code, locale) { Currency.getInstance(code).getDisplayName(locale) }
}

@Composable
fun CurrencyField(label: String, code: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedCard({ open = true }, modifier) {
        Column(Modifier.padding(12.dp)) {
            Note(label)
            Text(code, style = MaterialTheme.typography.titleLarge.merge(Figures))
            Note(currencyName(code))
        }
    }
    if (open) CurrencyDialog({ open = false }) { open = false; onPick(it) }
}

@Composable
private fun CurrencyDialog(close: () -> Unit, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val locale = LocalConfiguration.current.locales[0]
    val matches = CURRENCIES.map { it to Currency.getInstance(it).getDisplayName(locale) }
        .filter { (code, name) -> code.contains(query.trim(), true) || name.contains(query.trim(), true) }
    AlertDialog(close, confirmButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } }, text = {
        Column {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.search_currency)) })
            LazyColumn(Modifier.height(360.dp)) {
                items(matches, key = { it.first }) { (code, name) ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(code) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(code, Modifier.width(56.dp), style = MaterialTheme.typography.titleMedium.merge(Figures))
                        Text(name, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    })
}
