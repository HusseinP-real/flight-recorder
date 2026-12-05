package app.flyrecorder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.FlightTakeoff
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.flyrecorder.R
import app.flyrecorder.ui.components.BottomDissolve
import app.flyrecorder.ui.components.FloatingNavBar
import app.flyrecorder.ui.components.NavItem
import app.flyrecorder.ui.screens.AddFlightScreen
import app.flyrecorder.ui.screens.FlightsScreen
import app.flyrecorder.ui.screens.MapScreen
import app.flyrecorder.ui.screens.SettingsScreen
import app.flyrecorder.ui.screens.StatsScreen
import kotlinx.serialization.Serializable

@Serializable data object FlightsRoute
@Serializable data object StatsRoute
@Serializable data object MapRoute
@Serializable data object AddFlightRoute
@Serializable data object SettingsRoute

private val tabRoutes = listOf(FlightsRoute, StatsRoute, MapRoute)

@Composable
fun AppRoot() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val dest = entry?.destination
    val selectedTab = when {
        dest?.hasRoute<StatsRoute>() == true -> 1
        dest?.hasRoute<MapRoute>() == true -> 2
        dest?.hasRoute<FlightsRoute>() == true -> 0
        else -> -1
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        NavHost(nav, startDestination = FlightsRoute, modifier = Modifier.fillMaxSize()) {
            composable<FlightsRoute> { FlightsScreen(onOpenSettings = { nav.navigate(SettingsRoute) }) }
            composable<StatsRoute> { StatsScreen() }
            composable<MapRoute> { MapScreen() }
            composable<AddFlightRoute> { AddFlightScreen(onClose = { nav.popBackStack() }) }
            composable<SettingsRoute> { SettingsScreen(onBack = { nav.popBackStack() }) }
        }

        if (selectedTab >= 0) {
            BottomDissolve(Modifier.align(Alignment.BottomCenter))
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FloatingNavBar(
                    items = listOf(
                        NavItem(stringResource(R.string.nav_flights), Icons.Outlined.FlightTakeoff, Icons.Rounded.FlightTakeoff),
                        NavItem(stringResource(R.string.nav_stats), Icons.Outlined.BarChart, Icons.Rounded.BarChart),
                        NavItem(stringResource(R.string.nav_map), Icons.Outlined.Public, Icons.Rounded.Public),
                    ),
                    selectedIndex = selectedTab,
                    onSelect = { i ->
                        nav.navigate(tabRoutes[i]) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
                FloatingActionButton(
                    onClick = { nav.navigate(AddFlightRoute) },
                    shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                    modifier = Modifier.size(60.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add_flight), modifier = Modifier.size(28.dp))
                }
            }
        }
    }
}
