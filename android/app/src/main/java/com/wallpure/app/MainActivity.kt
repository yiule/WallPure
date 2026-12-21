package com.wallpure.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    LIBRARY("library", "收藏", Icons.Rounded.Bookmark)
}

private val PillEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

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

    var exploreBarsVisible by remember { mutableStateOf(true) }
    LaunchedEffect(currentRoute) {
        if (currentRoute != TopTab.EXPLORE.route) {
            exploreBarsVisible = true
        }
    }

    val pillVisible = if (currentRoute == TopTab.EXPLORE.route) exploreBarsVisible else true

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        NavHost(
            navController = navController,
            startDestination = TopTab.EXPLORE.route,
            modifier = Modifier.fillMaxSize()
        ) {
            composable(TopTab.EXPLORE.route) {
                ExploreScreen(
                    viewModel = exploreViewModel,
                    container = container,
                    onOpenDetail = { list, index ->
                        container.detailSessionStore.open(list, index)
                        navController.navigate("detail")
                    },
                    onOpenSettings = {
                        navController.navigate("settings") {
                            launchSingleTop = true
                        }
                    },
                    onBarsVisibilityChange = { exploreBarsVisible = it },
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
            composable("settings") {
                SettingsScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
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

        if (showBottomBar) {
            FloatingBottomNavPill(
                currentRoute = currentRoute,
                visible = pillVisible,
                onSelect = { tab ->
                    navController.navigate(tab.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 14.dp)
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = if (showBottomBar && pillVisible) 78.dp else 16.dp)
        )
    }
}

@Composable
private fun FloatingBottomNavPill(
    currentRoute: String?,
    visible: Boolean,
    onSelect: (TopTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val slideDistancePx = remember(density) { with(density) { 88.dp.toPx() } }
    val hideProgress by animateFloatAsState(
        targetValue = if (visible) 0f else 1f,
        animationSpec = tween(durationMillis = 230, easing = PillEaseOut),
        label = "floatingPillHide"
    )
    if (hideProgress >= 0.99f && !visible) return

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val pillBg = if (isDark) {
        Color(0xFF141418).copy(alpha = 0.86f)
    } else {
        Color.White.copy(alpha = 0.92f)
    }
    val borderColor = if (isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.Black.copy(alpha = 0.10f)
    }
    val selectedBg = if (isDark) {
        Color.White.copy(alpha = 0.12f)
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val selectedTint = if (isDark) {
        Color.White
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    val unselectedTint = if (isDark) {
        Color(0xFF9E9EA6)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = CircleShape,
        color = pillBg,
        shadowElevation = 10.dp,
        modifier = modifier
            .graphicsLayer {
                translationY = hideProgress * slideDistancePx
                alpha = (1f - hideProgress).coerceIn(0f, 1f)
            }
            .height(56.dp)
            .border(0.75.dp, borderColor, CircleShape)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TopTab.entries.forEach { tab ->
                val selected = currentRoute == tab.route
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(if (selected) selectedBg else Color.Transparent)
                        .clickable(
                            enabled = visible,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(tab) }
                        .padding(horizontal = if (selected) 16.dp else 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (selected) selectedTint else unselectedTint,
                        modifier = Modifier.size(22.dp)
                    )
                    if (selected) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = tab.label,
                            color = selectedTint,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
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
