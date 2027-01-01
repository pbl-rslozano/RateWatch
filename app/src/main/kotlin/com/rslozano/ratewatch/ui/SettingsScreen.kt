package com.rslozano.ratewatch.ui

import android.content.Intent
import android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rslozano.ratewatch.R
import com.rslozano.ratewatch.RateCheckWorker
import com.rslozano.ratewatch.core.AppState
import com.rslozano.ratewatch.core.OpenExchangeRates
import com.rslozano.ratewatch.rateWatch

@Composable
fun SettingsScreen(state: AppState, actions: Actions, openAbout: () -> Unit) {
    val context = LocalContext.current
    val settings = state.settings
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(stringResource(R.string.check_every))
        Choices(listOf(1, 3, 6, 12).map { it to stringResource(R.string.hours, it.toString()) }, settings.checkHours) { hours ->
            actions.change { it.copy(settings = it.settings.copy(checkHours = hours)) }
            RateCheckWorker.schedule(context, hours)
        }
        Note(stringResource(R.string.check_every_help))

        Heading(stringResource(R.string.reliable_alerts))
        NotificationsOffNotice()
        Note(stringResource(R.string.reliable_help))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ context.startActivity(Intent(ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }) { Text(stringResource(R.string.battery_settings)) }
            OutlinedButton({ context.rateWatch.notifications.showTest() }) { Text(stringResource(R.string.send_test)) }
        }

        Heading(stringResource(R.string.hourly_rates))
        Note(stringResource(R.string.hourly_help))
        var key by rememberSaveable(settings.openExchangeRatesKey) { mutableStateOf(settings.openExchangeRatesKey) }
        OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.app_id)) })
        if (settings.openExchangeRatesKey.isNotEmpty() && state.lastError == null && state.activeSource != OpenExchangeRates.ID)
            Notice(stringResource(R.string.key_not_working))
        val valid = key.trim().all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }
        OutlinedButton({
            val trimmed = key.trim()
            actions.background {
                context.rateWatch.store.update { it.copy(settings = it.settings.copy(openExchangeRatesKey = trimmed)) }
                context.rateWatch.checker.check()
            }
        }, enabled = valid && key.trim() != settings.openExchangeRatesKey) { Text(stringResource(R.string.save)) }

        Heading(stringResource(R.string.theme))
        Choices(listOf("system" to stringResource(R.string.theme_system), "light" to stringResource(R.string.theme_light), "dark" to stringResource(R.string.theme_dark)), settings.theme) { theme ->
            actions.change { it.copy(settings = it.settings.copy(theme = theme)) }
        }

        Heading(stringResource(R.string.about))
        OutlinedButton(openAbout) { Text(stringResource(R.string.about_link)) }
        Note(stringResource(R.string.disclaimer))
    }
}
