package com.rslozano.ratewatch.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rslozano.ratewatch.*
import com.rslozano.ratewatch.R
import com.rslozano.ratewatch.core.*
import java.util.UUID

@Composable
fun AlertsScreen(state: AppState, actions: Actions, edit: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { NotificationsOffNotice() }
        if (state.rules.isEmpty()) item { Text(stringResource(R.string.alerts_empty), Modifier.padding(vertical = 16.dp)) }
        items(state.rules, key = { it.id }) { rule ->
            Card({ edit(rule.id) }, colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(rule.pair.toString(), style = MaterialTheme.typography.titleMedium.copy(fontFamily = Grotesk))
                        Text(describe(rule.kind, rule.value, rule.windowDays), style = MaterialTheme.typography.bodyMedium)
                        Note(stringResource(if (rule.repeat) R.string.rule_repeat else R.string.rule_once))
                    }
                    val label = stringResource(R.string.alert_on)
                    Switch(rule.enabled, { on ->
                        // Switching on again is a fresh start.
                        actions.change { s -> s.withRule(rule.copy(enabled = on, armed = true, lastFired = null)) }
                    }, Modifier.semantics { contentDescription = label })
                }
            }
        }
        item {
            Button({ edit("new:${state.pairs.firstOrNull() ?: "USD/PHP"}") }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.add_alert))
            }
        }
        if (state.events.isNotEmpty()) item { Heading(stringResource(R.string.history)) }
        items(state.events) { event ->
            Column(Modifier.padding(vertical = 4.dp)) {
                Text("${event.pair}  ${describe(event.kind, event.value, event.windowDays)}", style = MaterialTheme.typography.bodyMedium)
                Note("${quote(event.pair, event.rate)} · ${formatTime(event.at)}")
            }
        }
    }
}

private fun AppState.withRule(rule: AlertRule) =
    copy(rules = if (rules.any { it.id == rule.id }) rules.map { if (it.id == rule.id) rule else it } else rules + rule)

@Composable
fun describe(kind: AlertKind, value: Double, days: Int): String {
    val percent = ltr("${formatRate(value)}%")
    return when (kind) {
        AlertKind.RISES_TO -> stringResource(R.string.rule_rises_to, formatRate(value))
        AlertKind.FALLS_TO -> stringResource(R.string.rule_falls_to, formatRate(value))
        AlertKind.UP_PERCENT -> stringResource(R.string.rule_up, percent, daysLabel(days))
        AlertKind.DOWN_PERCENT -> stringResource(R.string.rule_down, percent, daysLabel(days))
        AlertKind.MOVES_PERCENT -> stringResource(R.string.rule_moves, percent, daysLabel(days))
    }
}

@Composable
fun NotificationsOffNotice() {
    val context = LocalContext.current
    // Read again whenever the user comes back from the phone's settings.
    var tick by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { granted -> tick++; if (!granted) openNotificationSettings(context) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++ }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val allowed = remember(tick) { context.rateWatch.notifications.canShow() }
    if (!allowed) Notice(stringResource(R.string.notifications_off), stringResource(R.string.turn_on)) {
        if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotificationSettings(context)
    }
}

private fun openNotificationSettings(context: Context) = context.startActivity(
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))

@Composable
fun AlertEditor(state: AppState, key: String, actions: Actions, close: () -> Unit) {
    val existing = remember(key) { state.rules.find { it.id == key } }
    var pairText by rememberSaveable { mutableStateOf((existing?.pair ?: parsePair(key.removePrefix("new:"))).toString()) }
    var kind by rememberSaveable { mutableStateOf(existing?.kind ?: AlertKind.RISES_TO) }
    var value by rememberSaveable { mutableStateOf(existing?.let { it.value.toBigDecimal().stripTrailingZeros().toPlainString() } ?: "") }
    var days by rememberSaveable { mutableIntStateOf(existing?.windowDays ?: 1) }
    var repeat by rememberSaveable { mutableStateOf(existing?.repeat ?: false) }
    val pair = parsePair(pairText)
    val rate = state.history.lastOrNull()?.rate(pair)
    val number = parseNumber(value)
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(RequestPermission()) { close() }

    fun save() {
        val rule = AlertRule(existing?.id ?: UUID.randomUUID().toString(), pair, kind, number!!, days, repeat)
        actions.change { it.withRule(rule) }
        if (Build.VERSION.SDK_INT >= 33 && !context.rateWatch.notifications.canShow()) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else close()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PairFields(pair) { pairText = it.toString() }
        if (rate != null && pair.base != pair.quote) Text(stringResource(R.string.current_rate, quote(pair, rate)), style = MaterialTheme.typography.titleMedium)
        if (pair.base == pair.quote) Notice(stringResource(R.string.same_currency))
        else if (pair.isFixed) Notice(stringResource(R.string.fixed_pair))
        Heading(stringResource(R.string.tell_me_when))
        Column(Modifier.selectableGroup()) {
            listOf(AlertKind.RISES_TO to R.string.kind_rises_to, AlertKind.FALLS_TO to R.string.kind_falls_to, AlertKind.UP_PERCENT to R.string.kind_up,
                AlertKind.DOWN_PERCENT to R.string.kind_down, AlertKind.MOVES_PERCENT to R.string.kind_moves).forEach { (k, label) ->
                Row(Modifier.fillMaxWidth().selectable(kind == k, role = Role.RadioButton) {
                    if (k.isTarget != kind.isTarget) { value = ""; repeat = !k.isTarget }
                    kind = k
                }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(kind == k, null, Modifier.padding(end = 12.dp)); Text(stringResource(label))
                }
            }
        }
        val bad = value.isNotBlank() && number == null
        OutlinedTextField(value, { value = it }, Modifier.fillMaxWidth(), singleLine = true, isError = bad,
            label = { Text(stringResource(if (kind.isTarget) R.string.target_rate else R.string.percent)) },
            suffix = { Text(if (kind.isTarget) pair.quote else "%") },
            supportingText = if (bad) ({ Text(stringResource(R.string.enter_number)) }) else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        if (number != null && rate != null && (kind == AlertKind.RISES_TO && rate >= number || kind == AlertKind.FALLS_TO && rate <= number))
            Note(stringResource(R.string.already_there))
        if (!kind.isTarget) {
            Text(stringResource(R.string.within), style = MaterialTheme.typography.labelLarge)
            Choices(listOf(1, 7, 30).map { it to daysLabel(it) }, days) { days = it }
        }
        Row(Modifier.fillMaxWidth().toggleable(repeat, role = Role.Switch) { repeat = it }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(stringResource(R.string.repeat)); Note(stringResource(R.string.repeat_help)) }
            Switch(repeat, null)
        }
        Button(::save, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = number != null && pair.base != pair.quote) { Text(stringResource(R.string.save)) }
        if (existing != null) TextButton({ actions.change { s -> s.copy(rules = s.rules.filter { it.id != existing.id }) }; close() }, Modifier.align(Alignment.CenterHorizontally)) {
            Icon(painterResource(R.drawable.ic_delete), null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.delete))
        }
    }
}

/** Accepts Arabic digits and either decimal mark; null unless it is a number above zero. */
fun parseNumber(text: String): Double? {
    val plain = text.trim().map { if (it.isDigit()) Character.getNumericValue(it).digitToChar() else if (it == ',' || it == '\u066B') '.' else it }.joinToString("")
    return if (Regex("""\d*\.?\d+|\d+\.""").matches(plain)) plain.toDouble().takeIf { it > 0 } else null
}
