package com.wallpure.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.wallpure.app.ui.detail.DetailScreen
import com.wallpure.app.ui.explore.ExploreScreen
import com.wallpure.app.ui.explore.ExploreViewModel
import com.wallpure.app.ui.library.LibraryScreen
import com.wallpure.app.ui.library.LibraryViewModel
import com.wallpure.app.ui.search.SearchScreen
import com.wallpure.app.ui.search.SearchViewModel
import com.wallpure.app.ui.settings.SettingsScreen
import com.wallpure.app.ui.theme.WallPureTheme
import com.wallpure.app.util.DeepLinkParser
import kotlinx.coroutines.launch

private enum class TopTab(val route: String, val label: String, val icon: ImageVector) {
    EXPLORE("explore", "探索", Icons.Rounded.Explore),
    SEARCH("search", "搜索", Icons.Rounded.Search),
    LIBRARY("library", "收藏", Icons.Rounded.Bookmark),
    SETTINGS("settings", "设置", Icons.Rounded.Settings)
}

class MainActivity : ComponentActivity() {

    private var pendingDeepLinkId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        pendingDeepLinkId = extractWallpaperId(intent)

        val container = (application as WallPureApp).container
        setContent {
            val settings by container.settingsRepository.settingsFlow.collectAsState()
            WallPureTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor
            ) {
                WallPureRoot(
                    container = container,
                    deepLinkWallpaperId = pendingDeepLinkId,
                    onConsumeDeepLink = { pendingDeepLinkId = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLinkId = extractWallpaperId(intent)
    }

    private fun extractWallpaperId(intent: Intent?): String? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> DeepLinkParser.parseWallpaperId(intent.dataString)
            Intent.ACTION_SEND -> DeepLinkParser.parseWallpaperId(intent.getStringExtra(Intent.EXTRA_TEXT))
            else -> null
        }
    }
}

@Composable
private fun WallPureRoot(
    container: AppContainer,
    deepLinkWallpaperId: String?,
    onConsumeDeepLink: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // Request notification permission once on Android 13+ for download notifications
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val exploreViewModel: ExploreViewModel = viewModel(
        factory = singleArgFactory { ExploreViewModel(container) }
    )
    val searchViewModel: SearchViewModel = viewModel(
        factory = singleArgFactory { SearchViewModel(container) }
    )
    val libraryViewModel: LibraryViewModel = viewModel(
        factory = singleArgFactory { LibraryViewModel(container) }
    )

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(deepLinkWallpaperId) {
        if (!deepLinkWallpaperId.isNullOrBlank()) {
            onConsumeDeepLink()
            navController.navigate("detail?id=$deepLinkWallpaperId")
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = TopTab.entries.any { it.route == currentRoute }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopTab.EXPLORE.route,
            modifier = if (showBottomBar) Modifier.padding(bottom = innerPadding.calculateBottomPadding()) else Modifier
        ) {
            composable(TopTab.EXPLORE.route) {
                ExploreScreen(
                    viewModel = exploreViewModel,
                    container = container,
                    onOpenDetail = { list, index ->
                        container.detailSessionStore.open(list, index)
                        navController.navigate("detail")
                    },
                    onMessage = showMessage
                )
            }
            composable(TopTab.SEARCH.route) {
                SearchScreen(
                    viewModel = searchViewModel,
                    container = container,
                    onOpenDetail = { list, index ->
                        container.detailSessionStore.open(list, index)
                        navController.navigate("detail")
                    },
                    onMessage = showMessage
                )
            }
            composable(TopTab.LIBRARY.route) {
                LibraryScreen(
                    viewModel = libraryViewModel,
                    container = container,
                    onOpenDetail = { list, index ->
                        container.detailSessionStore.open(list, index)
                        navController.navigate("detail")
                    },
                    onMessage = showMessage
                )
            }
            composable(TopTab.SETTINGS.route) {
                SettingsScreen(
                    container = container,
                    onMessage = showMessage
                )
            }
            composable(
                route = "detail?id={id}",
                arguments = listOf(
                    navArgument("id") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { entry ->
                val explicitId = entry.arguments?.getString("id")
                DetailScreen(
                    container = container,
                    initialWallpaperId = explicitId,
                    onBack = { navController.popBackStack() },
                    onSearchQuery = { query ->
                        searchViewModel.searchWithQuery(query)
                        navController.navigate(TopTab.SEARCH.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onSearchColor = { hex ->
                        searchViewModel.searchWithColor(hex)
                        navController.navigate(TopTab.SEARCH.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onMessage = showMessage
                )
            }
        }
    }
}

private inline fun <reified VM : ViewModel> singleArgFactory(
    crossinline creator: () -> VM
): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = creator() as T
}
