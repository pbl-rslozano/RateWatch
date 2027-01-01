package com.rslozano.ratewatch.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rslozano.ratewatch.BuildConfig
import com.rslozano.ratewatch.R
import com.rslozano.ratewatch.core.AppState
import com.rslozano.ratewatch.core.CurrencyPair
import com.rslozano.ratewatch.rateWatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Tab(val label: Int, val icon: Int) {
    Watch(R.string.tab_watch, R.drawable.ic_watch), Strength(R.string.tab_strength, R.drawable.ic_strength),
    Alerts(R.string.tab_alerts, R.drawable.ic_alerts), Settings(R.string.tab_settings, R.drawable.ic_settings),
}

/** What the screens can do; changes are saved off the main thread. */
class Actions(private val scope: CoroutineScope, val change: ((AppState) -> AppState) -> Unit, val refresh: () -> Unit) {
    fun background(work: () -> Unit) { scope.launch(Dispatchers.IO) { work() } }
}

@Composable
fun RateWatchUi() {
    val app = LocalContext.current.rateWatch
    val state by app.store.state.collectAsState()
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    val actions = remember {
        Actions(scope, change = { edit -> scope.launch(Dispatchers.IO) { app.store.update(edit) } }, refresh = {
            if (!checking) {
                checking = true
                scope.launch {
                    try { withContext(Dispatchers.IO) { app.checker.check() } } finally { checking = false }
                }
            }
        })
    }
    LaunchedEffect(Unit) { actions.refresh() }

    RateWatchTheme(state.settings.theme) {
        var tab by rememberSaveable { mutableStateOf(Tab.Watch) }
        var openPair by rememberSaveable { mutableStateOf<String?>(null) }
        var editing by rememberSaveable { mutableStateOf<String?>(null) } // an alert id, or "new:USD/PHP"
        var about by rememberSaveable { mutableStateOf(false) }
        val overlay = editing != null || openPair != null || about
        fun back() { if (editing != null) editing = null else if (openPair != null) openPair = null else about = false }
        BackHandler(overlay || tab != Tab.Watch) { if (overlay) back() else tab = Tab.Watch }

        Scaffold(
            topBar = {
                when {
                    editing != null -> SubBar(stringResource(if (editing!!.startsWith("new:")) R.string.add_alert else R.string.edit_alert), ::back)
                    openPair != null -> SubBar(openPair!!, ::back)
                    about -> SubBar(stringResource(R.string.about_app), ::back)
                    else -> BrandBar(checking, actions.refresh)
                }
            },
            bottomBar = {
                if (!overlay) NavigationBar {
                    Tab.entries.forEach {
                        NavigationBarItem(selected = tab == it, onClick = { tab = it },
                            icon = { Icon(painterResource(it.icon), null) }, label = { Text(stringResource(it.label)) })
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                val edit = editing
                val pair = openPair
                when {
                    edit != null -> AlertEditor(state, edit, actions) { editing = null }
                    pair != null -> PairScreen(state, parsePair(pair), actions, { editing = "new:$pair" }, { openPair = it.toString() }, { openPair = null })
                    about -> AboutScreen()
                    tab == Tab.Watch -> WatchScreen(state, checking, actions) { openPair = it.toString() }
                    tab == Tab.Strength -> StrengthScreen(state)
                    tab == Tab.Alerts -> AlertsScreen(state, actions) { editing = it }
                    else -> SettingsScreen(state, actions) { about = true }
                }
            }
        }
    }
}

fun parsePair(text: String) = text.split("/").let { CurrencyPair(it[0], it[1]) }

@Composable
private fun BrandBar(checking: Boolean, refresh: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Bar).statusBarsPadding().heightIn(min = 64.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        AppLogo(40.dp)
        Spacer(Modifier.width(12.dp))
        Brand(Modifier.weight(1f))
        IconButton(refresh, enabled = !checking) {
            if (checking) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
            else Icon(painterResource(R.drawable.ic_refresh), stringResource(R.string.refresh), tint = Color.White)
        }
    }
}

@Composable
fun AppLogo(size: Dp) = Image(painterResource(R.drawable.app_logo), null, Modifier.size(size))

/** Name, maker, build: always in this order and always left to right. */
@Composable
fun Brand(modifier: Modifier = Modifier, full: Boolean = false) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier) {
            Text(buildAnnotatedString {
                withStyle(SpanStyle(brush = Brush.horizontalGradient(listOf(Color(0xFF6F9DFF), Color(0xFFB08BFF))))) { append("rsL") }
                append(" RateWatch")
            }, color = Color.White, fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 24.sp, maxLines = 1)
            val version = BuildConfig.VERSION_NAME + if (full) " (build ${BuildConfig.BUILD_DATE})" else ""
            Text("by rsLozano · $version", color = MetaOnBar, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
        }
    }
}

@Composable
private fun SubBar(title: String, back: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Bar).statusBarsPadding().heightIn(min = 64.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(back) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back), tint = Color.White) }
        Text(title, color = Color.White, fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    }
}
