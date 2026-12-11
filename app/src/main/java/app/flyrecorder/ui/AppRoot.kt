package app.flyrecorder.ui

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.runtime.CompositionLocalProvider
import dev.chrisbanes.haze.hazeSource
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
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
import app.flyrecorder.IncomingImport
import app.flyrecorder.R
import app.flyrecorder.ui.add.FlightDraft
import app.flyrecorder.ui.components.BottomDissolve
import app.flyrecorder.ui.components.FloatingNavBar
import app.flyrecorder.ui.components.NavItem
import app.flyrecorder.ui.detail.FlightDetailScreen
import app.flyrecorder.ui.home.HomeScreen
import app.flyrecorder.ui.add.AddFlightScreen
import app.flyrecorder.ui.add.AddFlightViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.toRoute
import app.flyrecorder.ui.importer.ImportScreen
import app.flyrecorder.ui.map.MapScreen
import app.flyrecorder.ui.scan.BoardingPassScanScreen
import app.flyrecorder.ui.scan.PictureImportScreen
import app.flyrecorder.ui.settings.SettingsScreen
import app.flyrecorder.ui.stats.StatsDetailScreen
import app.flyrecorder.ui.stats.StatsKind
import app.flyrecorder.ui.stats.StatsListScreen
import app.flyrecorder.ui.stats.StatsScreen
import app.flyrecorder.ui.stats.StatsYear
import app.flyrecorder.ui.review.YearReviewScreen
import kotlinx.serialization.Serializable
import app.flyrecorder.ui.share.ShareFlightScreen

@Serializable data object FlightsRoute
@Serializable data object StatsRoute
@Serializable data object MapRoute
@Serializable data object AddFlightRoute
@Serializable data object BoardingPassScanRoute
@Serializable data class PictureImportRoute(
    val imageUri: String? = null,
    val bcbpRaw: String? = null,
    val sharedText: String? = null,
)
@Serializable data class AddFlightPrefillRoute(val draftId: Int)
@Serializable data object SettingsRoute
@Serializable data object ImportFlightyRoute
@Serializable data object OnlineAiRoute
@Serializable data object AppearanceRoute
@Serializable data class FlightDetailRoute(val id: Long)
@Serializable data class EditFlightRoute(val id: Long)
@Serializable data class ShareFlightRoute(val id: Long)
/** [kind] is a [StatsKind] name; [year] null = all time. */
@Serializable data class StatsListRoute(val kind: String, val year: Int?)
@Serializable data class StatsDetailRoute(val kind: String, val key: String, val year: Int?)
@Serializable data class YearReviewRoute(val year: Int)

private object PrefillDraftStore {
    private var nextId = 1
    private val map = LinkedHashMap<Int, FlightDraft>()
    fun put(draft: FlightDraft): Int {
        val id = nextId++
        if (map.size >= 8) map.remove(map.keys.first())
        map[id] = draft
        return id
    }
    fun get(id: Int): FlightDraft = map[id] ?: FlightDraft()
}

private val tabRoutes = listOf(FlightsRoute, StatsRoute, MapRoute)

@Composable
fun AppRoot(
    incomingImport: IncomingImport? = null,
    onConsumeImport: () -> Unit = {},
) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val dest = entry?.destination
    val selectedTab = when {
        dest?.hasRoute<StatsRoute>() == true -> 1
        dest?.hasRoute<MapRoute>() == true -> 2
        dest?.hasRoute<FlightsRoute>() == true -> 0
        else -> -1
    }

    LaunchedEffect(incomingImport) {
        val item = incomingImport ?: return@LaunchedEffect
        val route = when (item) {
            is IncomingImport.Image -> PictureImportRoute(imageUri = item.uri.toString())
            is IncomingImport.Text -> PictureImportRoute(sharedText = item.text)
        }
        onConsumeImport()
        nav.navigate(route) { launchSingleTop = true }
    }

    val frosted = app.flyrecorder.ui.components.isFrosted()
    // Blur source for chrome outside the NavHost: the nav bar and the status-bar strip.
    val rootHaze = dev.chrisbanes.haze.rememberHazeState()

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        CompositionLocalProvider(app.flyrecorder.ui.components.LocalRootHaze provides rootHaze) {
        NavHost(
            nav,
            startDestination = FlightsRoute,
            modifier = Modifier.fillMaxSize().then(if (frosted) Modifier.hazeSource(rootHaze) else Modifier),
        ) {
            composable<FlightsRoute> {
                HomeScreen(
                    onOpenSettings = { nav.navigate(SettingsRoute) },
                    onOpenFlight = { id -> nav.navigate(FlightDetailRoute(id)) },
                )
            }
            composable<FlightDetailRoute> { entry ->
                FlightPageTheme(entry.toRoute<FlightDetailRoute>().id) {
                    FlightDetailScreen(
                        onBack = { nav.popBackStack() },
                        onEdit = { id -> nav.navigate(EditFlightRoute(id)) },
                        onShare = { id -> nav.navigate(ShareFlightRoute(id)) },
                    )
                }
            }
            composable<ShareFlightRoute> { entry ->
                val id = entry.toRoute<ShareFlightRoute>().id
                FlightPageTheme(id) { ShareFlightScreen(id, onBack = { nav.popBackStack() }) }
            }
            composable<EditFlightRoute> { entry ->
                val id = entry.toRoute<EditFlightRoute>().id
                AddFlightScreen(
                    onClose = { nav.popBackStack() },
                    onSaved = { nav.popBackStack() },
                    viewModel = viewModel(factory = AddFlightViewModel.editFactory(id)),
                )
            }
            composable<StatsRoute> {
                StatsScreen(
                    onOpenList = { kind, year -> nav.navigate(StatsListRoute(kind.name, year.year)) },
                    onOpenDetail = { kind, key, year -> nav.navigate(StatsDetailRoute(kind.name, key, year.year)) },
                    onOpenFlight = { id -> nav.navigate(FlightDetailRoute(id)) },
                    onOpenReview = { year -> nav.navigate(YearReviewRoute(year)) },
                )
            }
            composable<YearReviewRoute> { entry ->
                YearReviewScreen(entry.toRoute<YearReviewRoute>().year, onClose = { nav.popBackStack() })
            }
            composable<StatsListRoute> { entry ->
                val r = entry.toRoute<StatsListRoute>()
                StatsListScreen(
                    StatsKind.valueOf(r.kind), StatsYear(r.year),
                    onBack = { nav.popBackStack() },
                    onOpen = { key -> nav.navigate(StatsDetailRoute(r.kind, key, r.year)) },
                )
            }
            composable<StatsDetailRoute> { entry ->
                val r = entry.toRoute<StatsDetailRoute>()
                StatsDetailScreen(
                    StatsKind.valueOf(r.kind), r.key, StatsYear(r.year),
                    onBack = { nav.popBackStack() },
                    onOpenDetail = { kind, key -> nav.navigate(StatsDetailRoute(kind.name, key, r.year)) },
                    onOpenFlight = { id -> nav.navigate(FlightDetailRoute(id)) },
                )
            }
            composable<MapRoute> { MapScreen() }
            composable<AddFlightRoute> {
                AddFlightScreen(
                    onClose = { nav.popBackStack() },
                    onSaved = { id ->
                        nav.navigate(FlightDetailRoute(id)) { popUpTo<AddFlightRoute> { inclusive = true } }
                    },
                    onScanBoardingPass = { nav.navigate(BoardingPassScanRoute) },
                    onPickedScreenshot = { uri -> nav.navigate(PictureImportRoute(imageUri = uri.toString())) },
                )
            }
            composable<BoardingPassScanRoute> {
                BoardingPassScanScreen(
                    onClose = { nav.popBackStack() },
                    onScannedBcbp = { raw ->
                        nav.navigate(PictureImportRoute(bcbpRaw = raw)) {
                            popUpTo<BoardingPassScanRoute> { inclusive = true }
                        }
                    },
                    onPickedImage = { uri ->
                        nav.navigate(PictureImportRoute(imageUri = uri.toString())) {
                            popUpTo<BoardingPassScanRoute> { inclusive = true }
                        }
                    },
                )
            }
            composable<PictureImportRoute> { entry ->
                val r = entry.toRoute<PictureImportRoute>()
                PictureImportScreen(
                    imageUri = r.imageUri,
                    bcbpRaw = r.bcbpRaw,
                    sharedText = r.sharedText,
                    onClose = { nav.popBackStack() },
                    onOpenFlight = { id ->
                        nav.navigate(FlightDetailRoute(id)) { popUpTo<PictureImportRoute> { inclusive = true } }
                    },
                    onDoneMultiple = { nav.popBackStack(FlightsRoute, inclusive = false) },
                    onFillManual = { draft ->
                        val id = PrefillDraftStore.put(draft)
                        nav.navigate(AddFlightPrefillRoute(id)) { popUpTo<PictureImportRoute> { inclusive = true } }
                    },
                )
            }
            composable<AddFlightPrefillRoute> { entry ->
                val id = entry.toRoute<AddFlightPrefillRoute>().draftId
                val draft = PrefillDraftStore.get(id)
                AddFlightScreen(
                    onClose = { nav.popBackStack() },
                    onSaved = { savedId ->
                        nav.navigate(FlightDetailRoute(savedId)) { popUpTo<AddFlightPrefillRoute> { inclusive = true } }
                    },
                    viewModel = viewModel(
                        key = "prefill-$id",
                        factory = AddFlightViewModel.prefillFactory(draft),
                    ),
                )
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    onBack = { nav.popBackStack() },
                    onImportFlighty = { nav.navigate(ImportFlightyRoute) },
                    onOnlineAi = { nav.navigate(OnlineAiRoute) },
                    onAppearance = { nav.navigate(AppearanceRoute) },
                )
            }
            composable<AppearanceRoute> {
                app.flyrecorder.ui.settings.AppearanceScreen(onBack = { nav.popBackStack() })
            }
            composable<OnlineAiRoute> {
                app.flyrecorder.ui.settings.OnlineAiScreen(onBack = { nav.popBackStack() })
            }
            composable<ImportFlightyRoute> {
                ImportScreen(
                    onBack = { nav.popBackStack() },
                    onDone = { nav.popBackStack(FlightsRoute, inclusive = false) },
                )
            }
        }
        }

        // Status-bar scrim: content scrolls edge-to-edge but never collides with the clock/icons.
        // The year in review paints its own full-bleed colours, so it goes without. When Frosted,
        // pages with their own glass top bar (detail, stats drill-down, map) need none, and the
        // rest get a glass strip instead; the camera keeps the solid scrim (its preview isn't
        // drawn through the blur source).
        val surface = MaterialTheme.colorScheme.surface
        val ownTopChrome = dest?.hasRoute<FlightDetailRoute>() == true || dest?.hasRoute<StatsListRoute>() == true ||
            dest?.hasRoute<StatsDetailRoute>() == true || dest?.hasRoute<MapRoute>() == true
        val statusModifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .windowInsetsTopHeight(WindowInsets.statusBars.add(WindowInsets(top = 12.dp)))
        when {
            dest?.hasRoute<YearReviewRoute>() == true -> Unit
            frosted && ownTopChrome -> Unit
            frosted && dest?.hasRoute<BoardingPassScanRoute>() != true ->
                app.flyrecorder.ui.components.StatusBarGlass(rootHaze, statusModifier)
            else -> Box(statusModifier.background(Brush.verticalGradient(0.6f to surface, 1f to surface.copy(alpha = 0f))))
        }

        if (selectedTab >= 0) {
            // Glass takes the place of the halftone dissolve (§9).
            if (!frosted) BottomDissolve(Modifier.align(Alignment.BottomCenter))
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
                    haze = rootHaze,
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

/**
 * A flight page (detail, share card) in its airline's colours when Airline colours is on, painted
 * edge to edge so the page background changes too; sheets and dialogs opened from it inherit it.
 */
@Composable
private fun FlightPageTheme(flightId: Long, content: @Composable () -> Unit) {
    val repo = (LocalContext.current.applicationContext as app.flyrecorder.FlyApplication).container.flights
    val flight by remember(flightId) { repo.flight(flightId) }.collectAsState(initial = null)
    app.flyrecorder.ui.theme.AirlineTheme(flight?.airlineIata) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) { content() }
    }
}
