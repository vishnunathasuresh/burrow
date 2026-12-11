package app.burrow.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import app.burrow.core.model.*
import kotlinx.coroutines.flow.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as BurrowApplication
        setContent {
            val model: BurrowViewModel =
                viewModel(
                    factory =
                        viewModelFactory {
                            initializer {
                                BurrowViewModel(
                                    app.repository,
                                    app.preferences,
                                    app.acquisitionEngine,
                                    app.acquisitionProviders,
                                    app.publicationAcquirer,
                                )
                            }
                        }
                )
            val mode by model.theme.collectAsStateWithLifecycle()
            BurrowTheme(mode) {
                val darkIcons = MaterialTheme.colorScheme.background.luminance() > 0.5f
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = darkIcons
                        isAppearanceLightNavigationBars = darkIcons
                    }
                }
                BurrowApp(model)
            }
        }
    }
}

private enum class Destination(val route: String, val label: String, val glyph: Glyph) {
    HOME("home", "Home", Glyph.HOME),
    DISCOVER("discover", "Discover", Glyph.SEARCH),
    LIBRARY("library", "Library", Glyph.LIBRARY),
    READLIST("readlist", "Readlist", Glyph.BOOKMARK),
}

@Composable
fun BurrowApp(model: BurrowViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val wide =
        with(androidx.compose.ui.platform.LocalDensity.current) {
            androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp() >=
                700.dp
        }
    val snackbarHost = remember { SnackbarHostState() }
    val message by model.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHost.showSnackbar(message!!)
            model.clearMessage()
        }
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHost) },
        bottomBar = {
            if (!wide && route in Destination.entries.map { it.route })
                NavigationBar {
                    Destination.entries.forEach { d ->
                        NavigationBarItem(
                            selected = route == d.route,
                            onClick = {
                                nav.navigate(d.route) {
                                    popUpTo("home") { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { BurrowIcon(d.glyph) },
                            label = { Text(d.label) },
                        )
                    }
                }
        },
    ) { insets ->
        Row(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).imePadding()) {
            if (wide && route in Destination.entries.map { it.route })
                NavigationRail {
                    Destination.entries.forEach { d ->
                        NavigationRailItem(
                            selected = route == d.route,
                            onClick = {
                                nav.navigate(d.route) {
                                    popUpTo("home") { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { BurrowIcon(d.glyph) },
                            label = { Text(d.label) },
                        )
                    }
                    NavigationRailItem(
                        selected = false,
                        onClick = { nav.navigate("settings") },
                        icon = { BurrowIcon(Glyph.SETTINGS) },
                        label = { Text("Settings") },
                    )
                }
            NavHost(
                navController = nav,
                startDestination = "home",
                modifier = Modifier.weight(1f),
            ) {
                composable("home") {
                    HomeScreen(
                        model,
                        { nav.navigate("details/${it.key.encodeRoute()}") },
                        { nav.navigate("series/${it.encodeRoute()}") },
                        { nav.navigate("settings") },
                        { nav.navigate("discover") },
                    )
                }
                composable("discover") {
                    DiscoverScreen(
                        model,
                        { nav.navigate("details/${it.key.encodeRoute()}") },
                        { nav.navigate("settings") },
                    )
                }
                composable("library") {
                    SavedScreen(
                        model,
                        false,
                        { nav.navigate("details/${it.key.encodeRoute()}") },
                        { nav.navigate("series/${it.encodeRoute()}") },
                        { nav.navigate("settings") },
                    )
                }
                composable("readlist") {
                    SavedScreen(
                        model,
                        true,
                        { nav.navigate("details/${it.key.encodeRoute()}") },
                        { nav.navigate("series/${it.encodeRoute()}") },
                        { nav.navigate("settings") },
                    )
                }
                composable("settings") { SettingsScreen(model) { nav.popBackStack() } }
                composable(
                    "details/{key}",
                    arguments = listOf(navArgument("key") { type = NavType.StringType }),
                ) {
                    DetailsScreen(
                        model,
                        it.arguments?.getString("key")?.decodeRoute().orEmpty(),
                        { nav.popBackStack() },
                        { nav.navigate("series/${it.encodeRoute()}") },
                    )
                }
                composable(
                    "series/{key}",
                    arguments = listOf(navArgument("key") { type = NavType.StringType }),
                ) {
                    SeriesScreen(
                        model,
                        it.arguments?.getString("key")?.decodeRoute().orEmpty(),
                        { nav.navigate("details/${it.key.encodeRoute()}") },
                        { nav.navigate("series/${it.encodeRoute()}") },
                        { nav.popBackStack() },
                    )
                }
            }
        }
    }
}

private fun String.encodeRoute() = java.net.URLEncoder.encode(this, "UTF-8")

private fun String.decodeRoute() = java.net.URLDecoder.decode(this, "UTF-8")
