package com.invi.app.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.invi.app.ui.navigation.InviRoute
import com.invi.app.ui.screens.CameraScannerScreen
import com.invi.app.ui.screens.EventDetailsScreen
import com.invi.app.ui.screens.HistoryScreen
import com.invi.app.ui.screens.HomeScreen
import com.invi.app.ui.screens.ReviewScreen
import com.invi.app.ui.screens.ScanningScreen
import com.invi.app.ui.screens.SettingsScreen
import com.invi.app.ui.screens.SplashScreen
import com.invi.app.ui.theme.InviLavender
import com.invi.app.ui.theme.InviTheme

private data class BottomNavTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val bottomTabs = listOf(
    BottomNavTab(InviRoute.HOME, "Home", Icons.Rounded.Home),
    BottomNavTab(InviRoute.HISTORY, "History", Icons.Rounded.History),
    BottomNavTab(InviRoute.SETTINGS, "Settings", Icons.Rounded.Settings)
)

@Composable
fun InviApp(viewModel: InviViewModel) {
    val activity = LocalContext.current as? Activity
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val calendarState by viewModel.calendarState.collectAsStateWithLifecycle()
    val calendarSaveState by viewModel.saveState.collectAsStateWithLifecycle()
    val allScans by viewModel.allScans.collectAsStateWithLifecycle()
    val recentScans by viewModel.recentScans.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    // Android Photo Picker launcher (no storage permissions needed)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.startScan(uri)
    }

    // Fallback Gallery / Document picker supporting JPG, JPEG, PNG, WebP
    val galleryFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.startScan(uri)
    }

    // Google Identity Services OAuth consent launcher (primary)
    val authConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onAuthConsentResult(result.resultCode, result.data, activity)
    }

    // Fallback Google account picker launcher (recovers on OEM code 8 INTERNAL_ERROR)
    val accountPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onFallbackAccountPicked(result.resultCode, result.data)
    }

    // Fallback Google consent screen launcher (UserRecoverableAuthException)
    val fallbackConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onFallbackConsentResult(result.resultCode)
    }

    val openImagePicker: () -> Unit = {
        runCatching {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }.onFailure {
            galleryFallbackLauncher.launch(arrayOf("image/jpeg", "image/png", "image/webp", "image/*"))
        }
    }

    val openFilesPicker: () -> Unit = {
        galleryFallbackLauncher.launch(arrayOf("image/jpeg", "image/png", "image/webp"))
    }

    val openCameraScanner: () -> Unit = {
        navController.navigate(InviRoute.CAMERA) {
            launchSingleTop = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.NavigateToScanning -> {
                    navController.navigate(InviRoute.SCANNING) {
                        popUpTo(InviRoute.SPLASH) { inclusive = true }
                        launchSingleTop = true
                    }
                }
                is UiEvent.NavigateToReview -> {
                    navController.navigate(InviRoute.review(event.scanId)) {
                        popUpTo(InviRoute.SCANNING) { inclusive = true }
                        launchSingleTop = true
                    }
                }
                is UiEvent.NavigateToDetails -> {
                    navController.navigate(InviRoute.details(event.scanId)) {
                        popUpTo(InviRoute.HOME) { inclusive = false }
                        launchSingleTop = true
                    }
                }
                is UiEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
                is UiEvent.LaunchAuthConsent -> {
                    runCatching {
                        val request = IntentSenderRequest.Builder(event.pendingIntent).build()
                        authConsentLauncher.launch(request)
                    }.onFailure { e ->
                        snackbarHostState.showSnackbar("Could not open Google consent prompt: ${e.message}")
                    }
                }
                is UiEvent.LaunchAccountPicker -> {
                    runCatching {
                        accountPickerLauncher.launch(event.intent)
                    }.onFailure { e ->
                        snackbarHostState.showSnackbar("Could not open Google account picker: ${e.message}")
                    }
                }
                is UiEvent.LaunchFallbackConsent -> {
                    runCatching {
                        fallbackConsentLauncher.launch(event.intent)
                    }.onFailure { e ->
                        snackbarHostState.showSnackbar("Could not open Google consent screen: ${e.message}")
                    }
                }
            }
        }
    }

    val currentBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStack?.destination?.route
    val showBottomBar = currentRoute in setOf(InviRoute.HOME, InviRoute.HISTORY, InviRoute.SETTINGS)

    InviTheme(themeMode = prefs.themeMode) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        bottomTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.navigate(tab.route) {
                                            popUpTo(InviRoute.HOME) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = InviLavender,
                                    selectedTextColor = InviLavender,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = InviRoute.SPLASH,
                modifier = Modifier.padding(innerPadding)
            ) {
                composable(InviRoute.SPLASH) {
                    SplashScreen(
                        onFinished = {
                            if (scanState.isScanning) {
                                navController.navigate(InviRoute.SCANNING) {
                                    popUpTo(InviRoute.SPLASH) { inclusive = true }
                                }
                            } else {
                                navController.navigate(InviRoute.HOME) {
                                    popUpTo(InviRoute.SPLASH) { inclusive = true }
                                }
                            }
                        }
                    )
                }

                composable(InviRoute.HOME) {
                    HomeScreen(
                        preferences = prefs,
                        calendarState = calendarState,
                        recentScans = recentScans,
                        onCameraScanClick = openCameraScanner,
                        onScanClick = openImagePicker,
                        onBrowseFilesClick = openFilesPicker,
                        onConnectGoogle = { viewModel.connectGoogleAccount(activity) },
                        onAlternateSignIn = { viewModel.startAlternateGoogleSignIn() },
                        onRefreshCalendar = { viewModel.refreshUpcomingEvents() },
                        onOpenScan = { entity ->
                            if (entity.googleEventId != null) {
                                navController.navigate(InviRoute.details(entity.id))
                            } else {
                                navController.navigate(InviRoute.review(entity.id))
                            }
                        },
                        onSeeAllHistory = {
                            navController.navigate(InviRoute.HISTORY) {
                                popUpTo(InviRoute.HOME) { saveState = true }
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable(InviRoute.CAMERA) {
                    CameraScannerScreen(
                        onImageCaptured = { uri ->
                            navController.popBackStack()
                            viewModel.startScan(uri)
                        },
                        onPickFromGallery = {
                            navController.popBackStack()
                            openImagePicker()
                        },
                        onClose = { navController.popBackStack() }
                    )
                }

                composable(InviRoute.SCANNING) {
                    ScanningScreen(
                        scanState = scanState,
                        onRetry = { viewModel.retryLastScan() },
                        onPickAnother = openImagePicker,
                        onCancel = {
                            navController.navigate(InviRoute.HOME) {
                                popUpTo(InviRoute.SCANNING) { inclusive = true }
                            }
                        }
                    )
                }

                composable(
                    route = InviRoute.REVIEW,
                    arguments = listOf(navArgument("scanId") { type = NavType.LongType })
                ) { entry ->
                    val scanId = entry.arguments?.getLong("scanId") ?: return@composable
                    val entity by viewModel.observeScan(scanId).collectAsStateWithLifecycle(initialValue = null)
                    ReviewScreen(
                        entity = entity,
                        preferences = prefs,
                        calendarState = calendarState,
                        saveState = calendarSaveState,
                        duplicateScanWarning = scanState.duplicateWarning.takeIf { scanState.completedScanId == scanId },
                        onDismissDuplicateWarning = { viewModel.clearDuplicateWarning() },
                        onBack = { navController.popBackStack() },
                        onSaveDraft = { e, parsed -> viewModel.saveDraftEdits(e, parsed) },
                        onSaveToGoogleCalendar = { e, parsed, allowDup ->
                            viewModel.saveEventToGoogleCalendar(e, parsed, allowDup, activity)
                        },
                        onClearSaveState = { viewModel.clearSaveState() },
                        onConnectGoogle = { viewModel.connectGoogleAccount(activity) },
                        onScanAnother = openImagePicker
                    )
                }

                composable(
                    route = InviRoute.DETAILS,
                    arguments = listOf(navArgument("scanId") { type = NavType.LongType })
                ) { entry ->
                    val scanId = entry.arguments?.getLong("scanId") ?: return@composable
                    val entity by viewModel.observeScan(scanId).collectAsStateWithLifecycle(initialValue = null)
                    EventDetailsScreen(
                        entity = entity,
                        hasNextQueuedShare = viewModel.hasNextQueuedShare(),
                        onBack = { navController.popBackStack() },
                        onEditReview = { id -> navController.navigate(InviRoute.review(id)) },
                        onDelete = { id ->
                            viewModel.deleteScan(id)
                            navController.popBackStack()
                        },
                        onScanNext = { viewModel.processNextQueuedShare() },
                        onGoHome = {
                            navController.navigate(InviRoute.HOME) {
                                popUpTo(InviRoute.HOME) { inclusive = true }
                            }
                        }
                    )
                }

                composable(InviRoute.HISTORY) {
                    HistoryScreen(
                        scans = allScans,
                        onOpenScan = { entity ->
                            if (entity.googleEventId != null) {
                                navController.navigate(InviRoute.details(entity.id))
                            } else {
                                navController.navigate(InviRoute.review(entity.id))
                            }
                        },
                        onDeleteScan = { viewModel.deleteScan(it) },
                        onClearAll = { viewModel.clearHistory() },
                        onScanClick = openCameraScanner
                    )
                }

                composable(InviRoute.SETTINGS) {
                    SettingsScreen(
                        preferences = prefs,
                        calendarState = calendarState,
                        onConnectGoogle = { viewModel.connectGoogleAccount(activity) },
                        onAlternateSignIn = { viewModel.startAlternateGoogleSignIn() },
                        onDisconnectGoogle = { viewModel.disconnectGoogleAccount() },
                        onRefreshCalendars = { viewModel.refreshCalendars() },
                        onSelectCalendar = { viewModel.selectCalendar(it) },
                        onReminderChange = { viewModel.setDefaultReminderMinutes(it) },
                        onDurationChange = { viewModel.setDefaultDurationMinutes(it) },
                        onTimeZoneChange = { viewModel.setDefaultTimeZoneId(it) },
                        onThemeChange = { viewModel.setThemeMode(it) }
                    )
                }
            }
        }
    }
}
