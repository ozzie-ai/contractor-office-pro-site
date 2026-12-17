package com.derekflores.contractorofficepro.ui

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.derekflores.contractorofficepro.R
import com.derekflores.contractorofficepro.session.Session
import com.derekflores.contractorofficepro.session.Workspace
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable object HomeRoute
@Serializable object ClientsRoute
@Serializable object TruckRoute
@Serializable object SettingsRoute
@Serializable data class QuickRoute(val jobId: String? = null)
@Serializable data class JobRoute(val id: String)
@Serializable data class ClientRoute(val id: String)
@Serializable data class EstimateRoute(val id: String)
@Serializable data class QuestionsRoute(val estimateId: String)
@Serializable data class MaterialsRoute(val estimateId: String)

val LocalWorkspace = staticCompositionLocalOf<Workspace> { error("No workspace") }

/** Preferences that only affect this phone (bigger text). */
class Prefs(context: Context) {
    private val prefs = context.getSharedPreferences("cop.ui", Context.MODE_PRIVATE)
    var biggerText: Boolean
        get() = prefs.getBoolean("biggerText", false)
        set(value) = prefs.edit().putBoolean("biggerText", value).apply()
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AppRoot(session: Session) {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    var biggerText by remember { mutableStateOf(prefs.biggerText) }
    val state by session.state.collectAsState()
    val scope = rememberCoroutineScope()
    var splashDone by remember { mutableStateOf(SplashOnce.shown) }
    LaunchedEffect(Unit) { session.start() }
    LaunchedEffect(Unit) { if (!splashDone) { delay(1400); SplashOnce.shown = true; splashDone = true } }

    AppTheme(biggerText = biggerText) {
        // testTagsAsResourceId: lets UI automation find elements by their test tags.
        Box(Modifier.fillMaxSize().background(Theme.colors.canvas).semantics { testTagsAsResourceId = true }) {
            when (val s = if (splashDone) state else Session.State.Loading) {
                Session.State.Loading -> Splash()
                Session.State.NotConfigured -> Message(stringResource(R.string.home_backend_missing), null)
                Session.State.Offline -> Message(stringResource(R.string.auth_error_network), stringResource(R.string.common_try_again)) {
                    scope.launch { session.start() }
                }
                is Session.State.NeedsBusiness -> OnboardingScreen(session)
                is Session.State.Ready -> CompositionLocalProvider(LocalWorkspace provides s.workspace) {
                    val fromBook = stringResource(R.string.estimate_price_from_book)
                    val context = LocalContext.current
                    LaunchedEffect(s.workspace) {
                        s.workspace.repo.priceFromBookNote = fromBook
                        s.workspace.repo.formatBreakdown = { b ->
                            context.getString(R.string.estimate_breakdown, b.laborHours.stripTrailingZeros().toPlainString(), money(b.laborRate),
                                              money(b.materialCost + b.equipmentCost),
                                              b.markupFactor.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString())
                        }
                        s.workspace.sync.syncNow()
                    }
                    MainNav(biggerText = biggerText, onBiggerText = { biggerText = it; prefs.biggerText = it })
                }
            }
        }
    }
}

/** The splash plays once per app launch, not again when switching language recreates the screen. */
object SplashOnce { var shown = false }

/** Bottom padding so content scrolls clear of the floating tab bar. */
val TabBarClearance = 104.dp

@Composable
private fun MainNav(biggerText: Boolean, onBiggerText: (Boolean) -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route.orEmpty()
    val roots = listOf("HomeRoute", "ClientsRoute", "TruckRoute", "SettingsRoute")
    val tab = roots.indexOfFirst { route.endsWith(it) }
    val items = listOf(
        TabItem(stringResource(R.string.tab_jobs), Icons.Filled.Construction, "tab-jobs"),
        TabItem(stringResource(R.string.tab_clients), Icons.Filled.Groups, "tab-clients"),
        TabItem(stringResource(R.string.tab_truck), Icons.Filled.LocalShipping, "tab-truck"),
        TabItem(stringResource(R.string.tab_settings), Icons.Filled.Settings, "tab-settings"),
    )
    Box(Modifier.fillMaxSize().background(Theme.colors.canvas)) {
        NavHost(
            nav, startDestination = HomeRoute, modifier = Modifier.fillMaxSize(),
            // iOS-style push: new screen slides in from the right over a slightly shifted previous one.
            enterTransition = { slideInHorizontally(tween(320)) { it } },
            exitTransition = { slideOutHorizontally(tween(320)) { -it / 4 } + fadeOut(tween(320), 0.6f) },
            popEnterTransition = { slideInHorizontally(tween(320)) { -it / 4 } },
            popExitTransition = { slideOutHorizontally(tween(320)) { it } },
        ) {
            composable<HomeRoute>(enterTransition = { fadeIn() }, exitTransition = { fadeOut(tween(200), 0.6f) }) { HomeScreen(nav) }
            composable<ClientsRoute>(enterTransition = { fadeIn() }, exitTransition = { fadeOut(tween(200), 0.6f) }) { ClientsScreen(nav) }
            composable<TruckRoute>(enterTransition = { fadeIn() }, exitTransition = { fadeOut(tween(200), 0.6f) }) { TruckScreen() }
            composable<SettingsRoute>(enterTransition = { fadeIn() }, exitTransition = { fadeOut(tween(200), 0.6f) }) { SettingsScreen(biggerText, onBiggerText) }
            composable<QuickRoute> { QuickEstimateScreen(nav, it.toRoute<QuickRoute>().jobId) }
            composable<JobRoute> { JobScreen(nav, it.toRoute<JobRoute>().id) }
            composable<ClientRoute> { ClientScreen(nav, it.toRoute<ClientRoute>().id) }
            composable<EstimateRoute> { EstimateScreen(nav, it.toRoute<EstimateRoute>().id) }
            composable<QuestionsRoute> { QuestionsScreen(nav, it.toRoute<QuestionsRoute>().estimateId) }
            composable<MaterialsRoute> { MaterialsScreen(nav, it.toRoute<MaterialsRoute>().estimateId) }
        }
        // Canvas-colored backdrop under the status bar so scrolled content doesn't run under the clock.
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Theme.colors.canvas.copy(alpha = 0.94f)).align(Alignment.TopCenter))
        AnimatedVisibility(tab >= 0, enter = fadeIn(), exit = fadeOut(tween(120)), modifier = Modifier.align(Alignment.BottomCenter)) {
            FloatingTabBar(items, tab.coerceAtLeast(0), onSelect = { i ->
                val target: Any = listOf(HomeRoute, ClientsRoute, TruckRoute, SettingsRoute)[i]
                nav.navigate(target) { popUpTo(HomeRoute) { inclusive = i == 0 }; launchSingleTop = true }
            })
        }
    }
}

/** Cold-launch wordmark: fades in large and blurred with wide letter spacing, then settles (like the iPhone splash). */
@Composable
private fun Splash() {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 140f)) }
    val p = progress.value
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.graphicsLayer { val s = 1.3f - 0.3f * p; scaleX = s; scaleY = s; alpha = (p * 2.5f).coerceAtMost(1f) }
                .blur(((1f - p) * 10f).coerceAtLeast(0f).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.Construction, null, tint = Theme.colors.accent,
                 modifier = Modifier.size(34.dp).graphicsLayer { val s = 0.6f + 0.4f * p; scaleX = s; scaleY = s })
            Text("Contractor Office Pro", fontSize = 30.sp, fontWeight = FontWeight.SemiBold, color = Theme.colors.accent,
                 letterSpacing = (9f - 9.6f * p).sp, maxLines = 1, modifier = Modifier.padding(top = 14.dp))
            Text(stringResource(R.string.splash_tagline), color = Theme.colors.muted, fontSize = 15.sp,
                 modifier = Modifier.padding(top = 14.dp).graphicsLayer { alpha = ((p - 0.6f) / 0.4f).coerceIn(0f, 1f) })
        }
    }
}

@Composable
private fun Message(text: String, action: String?, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, fontSize = 20.sp, textAlign = TextAlign.Center)
        if (action != null) BigButton(action, onAction, Modifier.padding(top = 24.dp))
    }
}
