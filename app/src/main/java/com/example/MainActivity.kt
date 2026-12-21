package com.example

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import com.example.ui.theme.AppIcons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.data.bible.BibleVerse
import com.example.data.cloud.CloudSyncRepository
import com.example.data.user.ReaderTheme
import com.example.data.user.UserDatabase
import com.example.data.user.UserPreferencesRepository
import com.example.ui.LocaleHelper
import com.example.ui.TikBibleViewModel
import com.example.ui.auth.AiSignInPromptDialog
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOut
import com.example.ui.cloud.CloudSyncSnapshot
import com.example.ui.cloud.CloudSyncViewModel
import com.example.ui.cloud.CloudUiState
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PermissionRecoveryScreen
import com.example.ui.screens.ProgressScreen
import com.example.ui.screens.ReaderScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.TikBibleTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object Routes {
    const val HOME = "home"
    const val READER = "reader"
    const val PROGRESS = "progress"
    const val SETTINGS = "settings"
    const val PERMISSION_RECOVERY = "permission_recovery"
}

class MainActivity : ComponentActivity() {

    private var openTodayTrigger = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        if (intent?.action == ACTION_OPEN_TODAY_READER) {
            openTodayTrigger.value = true
        }
        setContent {
            val auth = remember { Firebase.auth }
            val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val credentialManager = remember(context) { CredentialManager.create(context) }

            LaunchedEffect(Unit) {
                if (auth.currentUser == null) {
                    attemptAutoSignIn(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = {},
                        onUnauthenticated = {},
                        scope = scope,
                    )
                }
            }

            CompositionLocalProvider(
                LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalOnBackPressedDispatcherOwner provides this@MainActivity,
            ) {
                AppHost(
                    user = currentUser,
                    openTodayRequested = openTodayTrigger.value,
                    onConsumedOpenToday = { openTodayTrigger.value = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == ACTION_OPEN_TODAY_READER) {
            openTodayTrigger.value = true
        }
    }

    companion object {
        const val ACTION_OPEN_TODAY_READER = "com.example.ACTION_OPEN_TODAY_READER"
    }
}

@Composable
private fun AppHost(
    user: FirebaseUser?,
    openTodayRequested: Boolean,
    onConsumedOpenToday: () -> Unit,
) {
    val viewModel: TikBibleViewModel = viewModel(
        key = "reader_main",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                TikBibleViewModel(app)
            }
        },
    )
    val syncViewModel: CloudSyncViewModel? = user?.let { signedInUser ->
        key(signedInUser.uid) {
            viewModel(
                key = "sync_${signedInUser.uid}",
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        CloudSyncViewModel(
                            repository = CloudSyncRepository(db),
                            prefs = UserPreferencesRepository(app),
                            currentUserId = signedInUser.uid,
                        )
                    }
                },
            )
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val cloudSyncState = syncViewModel?.syncState?.collectAsStateWithLifecycle()?.value
    val lifecycleOwner = LocalLifecycleOwner.current
    val baseContext = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(baseContext) { CredentialManager.create(baseContext) }
    var showSignInDialog by remember { mutableStateOf(false) }
    var pendingAiStudyTarget by remember { mutableStateOf<Pair<String, BibleVerse>?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndApps()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val localizedContext: Context = remember(state.settings.uiLanguage, baseContext) {
        LocaleHelper.wrapContext(baseContext, state.settings.uiLanguage)
    }
    val isAppDark = isSystemInDarkTheme() || state.settings.readerTheme == ReaderTheme.DARK

    CompositionLocalProvider(LocalContext provides localizedContext) {
        TikBibleTheme(
            darkTheme = isAppDark,
            uiLanguage = state.settings.uiLanguage,
        ) {
            if (!state.isReady) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (!state.settings.onboardingCompleted) {
                OnboardingScreen(state = state, viewModel = viewModel)
            } else {
                TikBibleMainShell(
                    viewModel = viewModel,
                    openTodayRequested = openTodayRequested,
                    onConsumedOpenToday = onConsumedOpenToday,
                    startDestination = Routes.READER,
                    isSignedIn = user != null,
                    onRequireSignInForAi = { transId, verse ->
                        pendingAiStudyTarget = transId to verse
                        showSignInDialog = true
                    },
                    onSignIn = {
                        pendingAiStudyTarget = null
                        showSignInDialog = true
                    },
                    accountDisplayName = user?.displayName,
                    accountEmail = user?.email,
                    cloudSyncState = cloudSyncState,
                    onSyncNow = { syncViewModel?.syncNow() },
                    onSignOut = {
                        signOut(
                            credentialManager = credentialManager,
                            scope = scope,
                            onBeforeSignOut = { syncViewModel?.prepareForSignOut() },
                        )
                    },
                )
            }

            if (showSignInDialog) {
                AiSignInPromptDialog(
                    onDismiss = {
                        showSignInDialog = false
                        pendingAiStudyTarget = null
                    },
                    onSignedIn = {
                        showSignInDialog = false
                        val target = pendingAiStudyTarget
                        pendingAiStudyTarget = null
                        if (target != null) {
                            viewModel.openVerseStudy(target.first, target.second)
                        }
                    },
                )
            }
        }
    }
}

@Composable
internal fun TikBibleMainShell(
    viewModel: TikBibleViewModel,
    openTodayRequested: Boolean,
    onConsumedOpenToday: () -> Unit,
    startDestination: String = Routes.HOME,
    isSignedIn: Boolean = true,
    onRequireSignInForAi: (translationId: String, verse: BibleVerse) -> Unit = { transId, verse ->
        viewModel.openVerseStudy(transId, verse)
    },
    onSignIn: () -> Unit = {},
    accountDisplayName: String? = null,
    accountEmail: String? = null,
    cloudSyncState: CloudUiState<CloudSyncSnapshot>? = null,
    onSyncNow: () -> Unit = {},
    onSignOut: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: startDestination
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(openTodayRequested) {
        if (openTodayRequested) {
            viewModel.openTodaysPassage()
            navController.navigate(Routes.READER) {
                launchSingleTop = true
            }
            onConsumedOpenToday()
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    val showBottomBar = currentRoute != Routes.PERMISSION_RECOVERY && currentRoute != Routes.READER

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == Routes.HOME,
                        onClick = {
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Default.Home, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_home)) },
                        modifier = Modifier.testTag("nav_home"),
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.READER,
                        onClick = {
                            navController.navigate(Routes.READER) {
                                popUpTo(Routes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(AppIcons.MenuBook, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_reader)) },
                        modifier = Modifier.testTag("nav_reader"),
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.PROGRESS,
                        onClick = {
                            navController.navigate(Routes.PROGRESS) {
                                popUpTo(Routes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(AppIcons.CalendarMonth, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_progress)) },
                        modifier = Modifier.testTag("nav_progress"),
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.SETTINGS,
                        onClick = {
                            navController.navigate(Routes.SETTINGS) {
                                popUpTo(Routes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_settings)) },
                        modifier = Modifier.testTag("nav_settings"),
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(Routes.HOME) {
                var showPlanSheet by remember { mutableStateOf(false) }
                HomeScreen(
                    state = state,
                    onReadToday = {
                        viewModel.openTodaysPassage()
                        navController.navigate(Routes.READER)
                    },
                    onResumeReading = {
                        viewModel.loadLastReadInFreeReader()
                        navController.navigate(Routes.READER)
                    },
                    onOpenPermissionRecovery = {
                        navController.navigate(Routes.PERMISSION_RECOVERY)
                    },
                    onCustomizePlan = { showPlanSheet = true },
                )
                if (showPlanSheet) {
                    com.example.ui.screens.ReadingPlanPickerSheet(
                        initialPlanType = com.example.domain.ReadingPlanType.fromId(state.settings.activePlanId),
                        initialCustomBookCodes = state.settings.customPlanBookCodes,
                        initialDailyGoal = state.settings.dailyGoalChapters,
                        uiLanguage = state.settings.uiLanguage,
                        onApply = { planType, books, dailyGoal ->
                            viewModel.applyReadingPlan(planType, books, dailyGoal)
                        },
                        onDismiss = { showPlanSheet = false },
                    )
                }
            }
            composable(Routes.READER) {
                ReaderScreen(
                    state = state,
                    viewModel = viewModel,
                    isSignedIn = isSignedIn,
                    onRequireSignInForAi = onRequireSignInForAi,
                    onDoneBackHome = {
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.HOME) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.READER) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    },
                )
            }
            composable(Routes.PROGRESS) {
                ProgressScreen(
                    state = state,
                    onOpenBookmark = { transId, bookCode, chapter, verse ->
                        viewModel.switchToTranslationAtVerse(transId, bookCode, chapter, verse)
                        navController.navigate(Routes.READER)
                    },
                    onDeleteBookmark = { transId, bookCode, chapter, verse ->
                        viewModel.toggleBookmark(
                            transId,
                            com.example.data.bible.BibleVerse(0L, bookCode, chapter, verse, "$verse", "", null),
                        )
                    },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    state = state,
                    viewModel = viewModel,
                    onOpenPermissions = {
                        navController.navigate(Routes.PERMISSION_RECOVERY)
                    },
                    accountDisplayName = accountDisplayName,
                    accountEmail = accountEmail,
                    cloudSyncState = cloudSyncState,
                    onSyncNow = onSyncNow,
                    onSignIn = onSignIn,
                    onSignOut = onSignOut,
                )
            }
            composable(Routes.PERMISSION_RECOVERY) {
                PermissionRecoveryScreen(
                    state = state,
                    onRefresh = viewModel::refreshPermissionsAndApps,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}
