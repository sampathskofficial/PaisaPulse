package com.paisapulse.navigation

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import com.paisapulse.ui.components.GlassBackground
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.paisapulse.app.AppContainer
import com.paisapulse.ui.home.HomeScreen
import com.paisapulse.ui.insights.InsightsScreen
import com.paisapulse.ui.settings.SettingsScreen
import com.paisapulse.ui.theme.PulseTheme
import com.paisapulse.ui.transactions.TransactionsScreen
import com.paisapulse.utils.Permissions

enum class Destination(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    HOME("home", "Home", Icons.Outlined.Home, Icons.Filled.Home),
    TRANSACTIONS("transactions", "Activity", Icons.Outlined.ReceiptLong, Icons.Filled.ReceiptLong),
    INSIGHTS("insights", "Insights", Icons.Outlined.Insights, Icons.Filled.Insights),
    SETTINGS("settings", "Settings", Icons.Outlined.Settings, Icons.Filled.Settings),
}

@Composable
fun PaisaPulseRoot(container: AppContainer) {
    val navController = rememberNavController()
    val hazeState = remember { HazeState() }
    NotificationPermissionRequest(container)

    // No Scaffold/Surface here any more, so provide the default text colour explicitly.
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
    Box(Modifier.fillMaxSize()) {
        // Everything behind the tab bar is a haze source so the bar can blur it like frosted glass.
        Box(Modifier.fillMaxSize().haze(hazeState)) {
            GlassBackground()
            NavHost(
                navController = navController,
                startDestination = Destination.HOME.route,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { fadeIn(tween(240)) + scaleIn(tween(240), initialScale = 0.985f) },
                exitTransition = { fadeOut(tween(160)) },
            ) {
                composable(Destination.HOME.route) {
                    HomeScreen(
                        container = container,
                        onOpenTransactions = { navController.navigateTab(Destination.TRANSACTIONS) },
                        onOpenInsights = { navController.navigateTab(Destination.INSIGHTS) },
                        onOpenSettings = { navController.navigateTab(Destination.SETTINGS) },
                    )
                }
                composable(Destination.TRANSACTIONS.route) { TransactionsScreen(container) }
                composable(Destination.INSIGHTS.route) { InsightsScreen(container) }
                composable(Destination.SETTINGS.route) { SettingsScreen(container) }
            }
        }
        GlassTabBar(
            navController = navController,
            hazeState = hazeState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        )
    }    }
}

private fun NavHostController.navigateTab(dest: Destination) {
    navigate(dest.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Floating, blurred capsule tab bar in the spirit of iOS "Liquid Glass". */
@Composable
private fun GlassTabBar(navController: NavHostController, hazeState: HazeState, modifier: Modifier = Modifier) {
    val backStack by navController.currentBackStackEntryAsState()
    val current = backStack?.destination
    val c = PulseTheme.colors
    val shape = RoundedCornerShape(32.dp)
    val style = HazeStyle(
        backgroundColor = MaterialTheme.colorScheme.background,
        tint = HazeTint(if (c.isDark) Color(0x991C1C1E) else Color(0xA6FFFFFF)),
        blurRadius = 28.dp,
        noiseFactor = 0.06f,
    )
    Row(
        modifier
            .fillMaxWidth()
            .height(66.dp)
            .clip(shape)
            .hazeChild(state = hazeState, style = style)
            .background(Brush.verticalGradient(0f to c.glassShine, 0.6f to Color.Transparent), shape)
            .border(1.dp, Brush.verticalGradient(listOf(c.glassEdgeTop, c.glassEdgeBottom)), shape)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Destination.entries.forEach { dest ->
            val selected = current?.hierarchy?.any { it.route == dest.route } == true
            val pillAlpha by animateFloatAsState(if (selected) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow), label = "tab-pill")
            val tint by animateColorAsState(if (selected) c.accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f), label = "tab-tint")
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(26.dp))
                    .background(c.accent.copy(alpha = (if (c.isDark) 0.22f else 0.12f) * pillAlpha))
                    .selectable(selected = selected, role = Role.Tab, onClick = { navController.navigateTab(dest) }),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(if (selected) dest.selectedIcon else dest.icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
                Spacer(Modifier.height(2.dp))
                Text(dest.label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
            }
        }
    }
}

/**
 * Android 13+: asks for POST_NOTIFICATIONS once on first launch. If denied the app keeps working;
 * Home shows a non-blocking card linking to system notification settings.
 */
@Composable
private fun NotificationPermissionRequest(container: AppContainer) {
    if (!Permissions.needsRuntimeNotificationPermission) return
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        container.permissionMonitor.refresh()
    }
    LaunchedEffect(Unit) {
        val settings = container.settingsRepository.current()
        if (!settings.notificationPermissionAsked && !container.permissionMonitor.state.value.postNotifications) {
            container.settingsRepository.update { it.copy(notificationPermissionAsked = true) }
            runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
}
