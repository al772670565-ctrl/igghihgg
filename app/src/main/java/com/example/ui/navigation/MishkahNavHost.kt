package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.AppContainer
import com.example.R
import com.example.ui.home.HomeScreen
import com.example.ui.index.SurahIndexScreen
import com.example.ui.library.MyLibraryScreen
import com.example.ui.mushaf.MushafScreen
import com.example.ui.mushaf.MushafViewModel
import com.example.ui.recitation.RecitationScreen
import com.example.ui.recitation.RecitationViewModel
import com.example.ui.search.QuranSearchScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.LocalMishkahColors
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object MushafRoute
@Serializable data object RecitationRoute
@Serializable data object MyLibraryRoute
@Serializable data object SettingsRoute
@Serializable data object IndexRoute
@Serializable data object SearchRoute

private data class NavTabItem<T : Any>(
    val route: T,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun MishkahRootScaffold(container: AppContainer) {
    val navController = rememberNavController()
    val mushafViewModel: MushafViewModel = viewModel(factory = MushafViewModel.Factory(container))
    val recitationViewModel: RecitationViewModel = viewModel(factory = RecitationViewModel.Factory(container))
    val snackbarMessage by mushafViewModel.snackbarMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = LocalMishkahColors.current

    var requestedLibrarySection by remember { mutableIntStateOf(0) }
    var libraryRequestSeq by remember { mutableIntStateOf(0) }
    var requestedRecitationTarget by remember { mutableStateOf<Triple<Int, Int, Int?>?>(null) }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            mushafViewModel.consumeSnackbar()
        }
    }

    val tabs = remember {
        listOf(
            NavTabItem(HomeRoute, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
            NavTabItem(MushafRoute, R.string.nav_mushaf, Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook, "nav_mushaf"),
            NavTabItem(RecitationRoute, R.string.nav_recitation, Icons.Filled.Mic, Icons.Outlined.Mic, "nav_recitation"),
            NavTabItem(MyLibraryRoute, R.string.nav_my_library, Icons.Filled.Bookmarks, Icons.Outlined.Bookmarks, "nav_my_library"),
            NavTabItem(SettingsRoute, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    fun navigateToTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = colors.pageBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = colors.secondarySurface) {
                        tabs.forEach { item ->
                            val selected = currentDest?.hasRoute(item.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = colors.secondarySurface) {
                        tabs.forEach { item ->
                            val selected = currentDest?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = HomeRoute
                    ) {
                        composable<HomeRoute> {
                            HomeScreen(
                                container = container,
                                onOpenMushaf = { page ->
                                    mushafViewModel.jumpToPageAndOptionalSelect(page)
                                    navigateToTab(MushafRoute)
                                },
                                onOpenRecitation = { surahId ->
                                    if (surahId != null) {
                                        recitationViewModel.selectSurahAndRange(surahId, 1, null)
                                    }
                                    navigateToTab(RecitationRoute)
                                },
                                onOpenMemorization = {
                                    requestedLibrarySection = 2
                                    libraryRequestSeq += 1
                                    navigateToTab(MyLibraryRoute)
                                },
                                onOpenKhatmah = {
                                    requestedLibrarySection = 3
                                    libraryRequestSeq += 1
                                    navigateToTab(MyLibraryRoute)
                                },
                                onOpenIndex = { navController.navigate(IndexRoute) },
                                onOpenSearch = { navController.navigate(SearchRoute) },
                                onListenLastSurah = { surahId, ayahNum, reciterId ->
                                    container.audioManager.playSurah(surahId, ayahNum, reciterId)
                                }
                            )
                        }
                        composable<MushafRoute> {
                            MushafScreen(
                                viewModel = mushafViewModel,
                                onOpenSearch = { navController.navigate(SearchRoute) },
                                onOpenIndex = { navController.navigate(IndexRoute) },
                                onStartRecitationForSurah = { surahId, startAyah ->
                                    recitationViewModel.selectSurahAndRange(surahId, startAyah, null)
                                    navigateToTab(RecitationRoute)
                                }
                            )
                        }
                        composable<RecitationRoute> {
                            val target = requestedRecitationTarget
                            RecitationScreen(
                                viewModel = recitationViewModel,
                                initialSurahId = target?.first,
                                initialStartAyah = target?.second ?: 1,
                                onBackToMushafPage = { page ->
                                    mushafViewModel.jumpToPageAndOptionalSelect(page)
                                    navigateToTab(MushafRoute)
                                }
                            )
                        }
                        composable<MyLibraryRoute> {
                            MyLibraryScreen(
                                container = container,
                                initialSection = requestedLibrarySection,
                                sectionRequestKey = libraryRequestSeq,
                                onOpenMushafRange = { page, startId, endId ->
                                    mushafViewModel.jumpToPageAndOptionalSelect(page, startId to endId)
                                    navigateToTab(MushafRoute)
                                },
                                onOpenMushafPage = { page ->
                                    mushafViewModel.jumpToPageAndOptionalSelect(page)
                                    navigateToTab(MushafRoute)
                                },
                                onStartRecitationRange = { surahId, startAyah, endAyah ->
                                    recitationViewModel.selectSurahAndRange(surahId, startAyah, endAyah)
                                    navigateToTab(RecitationRoute)
                                }
                            )
                        }
                        composable<SettingsRoute> {
                            SettingsScreen(container = container)
                        }
                        composable<IndexRoute> {
                            SurahIndexScreen(
                                container = container,
                                onNavigateToPage = { page ->
                                    mushafViewModel.jumpToPageAndOptionalSelect(page)
                                    navigateToTab(MushafRoute)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<SearchRoute> {
                            QuranSearchScreen(
                                quranRepository = container.quranRepository,
                                onResultClick = { page, ayahId ->
                                    mushafViewModel.jumpToPageAndOptionalSelect(page, ayahId to ayahId)
                                    navigateToTab(MushafRoute)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
