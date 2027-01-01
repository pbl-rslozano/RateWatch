package com.rslozano.ratewatch.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rslozano.ratewatch.BuildConfig
import com.rslozano.ratewatch.R
import com.rslozano.ratewatch.core.CURRENCIES

/** What the app can and cannot do. Keep the two lists true when features change. */
@Composable
fun AboutScreen() {
    val links = LocalUriHandler.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), Alignment.Center) { AppLogo(112.dp) }
        Surface(color = Bar, shape = MaterialTheme.shapes.medium) { Brand(Modifier.fillMaxWidth().padding(16.dp), full = true) }
        Text(stringResource(R.string.about_what), style = MaterialTheme.typography.bodyLarge)
        Heading(stringResource(R.string.can_title))
        stringArrayResource(R.array.about_can).forEach { Point(R.drawable.ic_check, LocalMoves.current.rise, it.replace("%1\$s", CURRENCIES.size.toString())) }
        Heading(stringResource(R.string.cannot_title))
        stringArrayResource(R.array.about_cannot).forEach { Point(R.drawable.ic_cross, MaterialTheme.colorScheme.onSurfaceVariant, it) }
        HorizontalDivider(Modifier.padding(top = 12.dp))
        Note(stringResource(R.string.privacy))
        Note(stringResource(R.string.sources))
        if (BuildConfig.CONTACT_EMAIL.isNotEmpty())
            TextButton({ links.openUri("mailto:${BuildConfig.CONTACT_EMAIL}?subject=rsL%20RateWatch") }) { Text(stringResource(R.string.contact)) }
    }
}

@Composable
private fun Point(icon: Int, color: Color, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Icon(painterResource(icon), null, Modifier.size(22.dp), tint = color)
    Text(text, style = MaterialTheme.typography.bodyMedium)
}
