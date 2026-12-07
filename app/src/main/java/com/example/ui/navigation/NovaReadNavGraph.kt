package com.example.ui.navigation

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.AppContainer
import com.example.security.AppLockVaultScreen
import com.example.security.SecuritySettings
import com.example.ui.screens.library.LibraryScreen
import com.example.ui.screens.library.LibraryViewModel
import com.example.ui.screens.reader.ReaderScreen
import com.example.ui.screens.reader.ReaderViewModel
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.screens.stats.StatsScreen
import com.example.ui.screens.stats.StatsViewModel
import com.example.ui.screens.vocab.VocabScreen
import com.example.ui.screens.vocab.VocabViewModel

sealed class TopLevelDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Library : TopLevelDestination(
        "library", "Library",
        Icons.AutoMirrored.Filled.LibraryBooks,
        Icons.AutoMirrored.Outlined.LibraryBooks
    )
    data object Stats : TopLevelDestination(
        "stats", "Insights",
        Icons.Filled.BarChart,
        Icons.Outlined.BarChart
    )
    data object Vocab : TopLevelDestination(
        "vocab", "Lexicon",
        Icons.Filled.School,
        Icons.Outlined.School
    )
    data object Settings : TopLevelDestination(
        "settings", "Settings",
        Icons.Filled.Tune,
        Icons.Outlined.Tune
    )
}

@Composable
fun NovaReadAppScaffold(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isReaderRoute = currentDestination?.route?.startsWith("reader/") == true

    val securitySettings by container.securityRepository.securitySettingsFlow
        .collectAsStateWithLifecycle(initialValue = SecuritySettings())
    val isAppUnlocked by container.securityRepository.isAppUnlockedThisSession
        .collectAsStateWithLifecycle()
    val showAppLock = securitySettings.isAppLockEnabled && securitySettings.hasPin && !isAppUnlocked

    val topDestinations = listOf(
        TopLevelDestination.Library,
        TopLevelDestination.Stats,
        TopLevelDestination.Vocab,
        TopLevelDestination.Settings
    )

    val libraryViewModel: LibraryViewModel = viewModel(
        factory = LibraryViewModel.Factory(
            container.libraryRepository,
            container.preferencesRepository,
            container.securityRepository
        )
    )
    val statsViewModel: StatsViewModel = viewModel(
        factory = StatsViewModel.Factory(container.statsRepository, container.preferencesRepository)
    )
    val vocabViewModel: VocabViewModel = viewModel(
        factory = VocabViewModel.Factory(container.vocabRepository)
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(
            container.preferencesRepository,
            container.securityRepository,
            container.libraryRepository,
            container.backupRestoreManager
        )
    )

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 680.dp && !isReaderRoute

            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (!isReaderRoute && !useNavRail) {
                        NavigationBar {
                            topDestinations.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag("nav_${dest.route}")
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
                    if (useNavRail) {
                        NavigationRail {
                            topDestinations.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) }
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = TopLevelDestination.Library.route,
                        modifier = Modifier.weight(1f).fillMaxSize()
                    ) {
                        composable(TopLevelDestination.Library.route) {
                            LibraryScreen(
                                viewModel = libraryViewModel,
                                onOpenBook = { bookId ->
                                    navController.navigate("reader/$bookId")
                                }
                            )
                        }
                        composable(TopLevelDestination.Stats.route) {
                            StatsScreen(viewModel = statsViewModel)
                        }
                        composable(TopLevelDestination.Vocab.route) {
                            VocabScreen(viewModel = vocabViewModel)
                        }
                        composable(TopLevelDestination.Settings.route) {
                            SettingsScreen(viewModel = settingsViewModel)
                        }
                        composable(
                            route = "reader/{bookId}",
                            arguments = listOf(navArgument("bookId") { type = NavType.LongType })
                        ) { entry ->
                            val bookId = entry.arguments?.getLong("bookId") ?: return@composable
                            val app = LocalContext.current.applicationContext as Application
                            val readerViewModel: ReaderViewModel = viewModel(
                                key = "reader_$bookId",
                                factory = ReaderViewModel.Factory(
                                    bookId = bookId,
                                    application = app,
                                    readerRepository = container.readerRepository,
                                    vocabRepository = container.vocabRepository,
                                    prefs = container.preferencesRepository
                                )
                            )
                            ReaderScreen(
                                viewModel = readerViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }

        if (showAppLock) {
            AppLockVaultScreen(
                biometricEnabled = securitySettings.biometricEnabled,
                onVerifyPin = { pin -> container.securityRepository.verifyPin(pin) },
                onUnlocked = { container.securityRepository.markAppUnlocked() }
            )
        }
    }
}
