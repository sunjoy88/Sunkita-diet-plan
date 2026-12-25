package com.example

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.ThemeMode
import com.example.ui.BuilderTab
import com.example.ui.SunkitaViewModel
import com.example.ui.components.AppRoutes
import com.example.ui.components.SunkitaBottomNavBar
import com.example.ui.components.SunkitaNavigationRail
import com.example.ui.screens.BiometricAuthHelper
import com.example.ui.screens.BiometricLockScreen
import com.example.ui.screens.DietPlansScreen
import com.example.ui.screens.LandingScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NewDietPlanScreen
import com.example.ui.screens.NewRecipeScreen
import com.example.ui.screens.NewTemplateScreen
import com.example.ui.screens.PdfPreviewScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.SunkitaTheme
import com.example.widget.RecentPlansWidgetProvider

class MainActivity : FragmentActivity() {
    private val deepLinkPlanIdState = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleWidgetIntent(intent)
        enableEdgeToEdge()
        setContent {
            val viewModel: SunkitaViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val deepLinkPlanId by deepLinkPlanIdState

            SunkitaTheme(darkTheme = useDark, dynamicColor = settings.useDynamicColor) {
                SunkitaAppRoot(
                    activity = this,
                    viewModel = viewModel,
                    deepLinkPlanId = deepLinkPlanId,
                    onConsumeDeepLink = { deepLinkPlanIdState.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetIntent(intent)
    }

    private fun handleWidgetIntent(intent: Intent?) {
        val planId = intent?.getLongExtra(RecentPlansWidgetProvider.EXTRA_PATIENT_PLAN_ID, -1L) ?: -1L
        if (planId > 0L) {
            deepLinkPlanIdState.value = planId
            intent?.removeExtra(RecentPlansWidgetProvider.EXTRA_PATIENT_PLAN_ID)
        }
    }
}

@Composable
private fun SunkitaAppRoot(
    activity: FragmentActivity,
    viewModel: SunkitaViewModel,
    deepLinkPlanId: Long?,
    onConsumeDeepLink: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    var isUnlocked by remember { mutableStateOf(false) }
    var initializedLock by remember { mutableStateOf(false) }
    var isAuthPromptInFlight by remember { mutableStateOf(false) }
    var promptCycle by remember { mutableStateOf(0) }
    var lockError by remember { mutableStateOf<String?>(null) }

    // Hide patient content in Android Recents & screenshots while privacy lock is enabled
    DisposableEffect(activity, settings.biometricLockEnabled) {
        if (settings.biometricLockEnabled) {
            activity.window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE,
            )
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose { }
    }

    // Decide initial lock state once DataStore emits real settings
    LaunchedEffect(settings.biometricLockEnabled) {
        if (!initializedLock) {
            isUnlocked = !settings.biometricLockEnabled
            initializedLock = true
        } else if (!settings.biometricLockEnabled) {
            isUnlocked = true
        }
    }

    // Auto-save active draft and re-lock IMMEDIATELY every time the user leaves the app
    DisposableEffect(lifecycleOwner, settings.biometricLockEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    viewModel.autoSaveDraftIfActive(silent = true)
                    if (settings.biometricLockEnabled && !isAuthPromptInFlight) {
                        isUnlocked = false
                        lockError = null
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (settings.biometricLockEnabled && !isUnlocked && !isAuthPromptInFlight) {
                        promptCycle += 1
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val launchPrompt: (String, String, () -> Unit) -> Unit = { title, subtitle, onSuccess ->
        if (!isAuthPromptInFlight) {
            isAuthPromptInFlight = true
            lockError = null
            BiometricAuthHelper.showPrompt(
                activity = activity,
                title = title,
                subtitle = subtitle,
                onSuccess = {
                    lockError = null
                    onSuccess()
                },
                onError = { err -> lockError = err },
                onFinished = { isAuthPromptInFlight = false },
            )
        }
    }

    val shouldShowLock = settings.biometricLockEnabled && !isUnlocked
    val canAuth = remember(shouldShowLock, promptCycle) { BiometricAuthHelper.canAuthenticate(activity) }

    Crossfade(targetState = shouldShowLock, label = "lock_gate_fade") { locked ->
        if (locked) {
            LaunchedEffect(promptCycle, canAuth) {
                if (canAuth && !isAuthPromptInFlight) {
                    launchPrompt(
                        "Unlock Sunkita",
                        "Verify your identity to access patient diet plans",
                    ) { isUnlocked = true }
                }
            }
            BiometricLockScreen(
                canAuthenticate = canAuth,
                errorMessage = lockError,
                onUnlockClick = {
                    launchPrompt(
                        "Unlock Sunkita",
                        "Verify your identity to access patient diet plans",
                    ) { isUnlocked = true }
                },
                onDisableAndContinue = {
                    viewModel.setBiometricLockEnabled(false)
                    isUnlocked = true
                },
            )
        } else {
            SunkitaApp(
                viewModel = viewModel,
                deepLinkPlanId = deepLinkPlanId,
                onConsumeDeepLink = onConsumeDeepLink,
                onRequestEnableLock = { onVerified ->
                    launchPrompt(
                        "Enable Privacy Lock",
                        "Confirm your device screen lock or biometric to protect Sunkita",
                    ) {
                        isUnlocked = true
                        onVerified()
                    }
                },
            )
        }
    }
}

@Composable
private fun SunkitaApp(
    viewModel: SunkitaViewModel,
    deepLinkPlanId: Long?,
    onConsumeDeepLink: () -> Unit,
    onRequestEnableLock: (onVerified: () -> Unit) -> Unit,
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val isSeeded by viewModel.isSeeded.collectAsStateWithLifecycle()
    val foods by viewModel.foods.collectAsStateWithLifecycle()
    val foodSources by viewModel.foodSources.collectAsStateWithLifecycle()
    val plans by viewModel.plans.collectAsStateWithLifecycle()
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    val recipes by viewModel.recipes.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val isBusyBackup by viewModel.isBusyBackup.collectAsStateWithLifecycle()
    val isCheckingUpdates by viewModel.isCheckingUpdates.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val pdfPreview by viewModel.pdfPreview.collectAsStateWithLifecycle()

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    // Route deep-link taps from the home screen widget directly into the patient plan
    LaunchedEffect(deepLinkPlanId, isSeeded) {
        if (deepLinkPlanId != null && isSeeded) {
            viewModel.loadExistingPlan(deepLinkPlanId, null)
            navController.navigate(AppRoutes.NEW_DIET_PLAN) {
                launchSingleTop = true
            }
            onConsumeDeepLink()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: AppRoutes.SPLASH
    val showTopLevelNav = currentRoute in setOf(
        AppRoutes.HOME,
        AppRoutes.DIET_PLANS,
        "${AppRoutes.LIBRARY}?tab={tab}",
        AppRoutes.LIBRARY,
        AppRoutes.SETTINGS,
    )
    val activeNavRoute = when {
        currentRoute.startsWith(AppRoutes.LIBRARY) -> AppRoutes.LIBRARY
        else -> currentRoute
    }

    val navigateTopLevel: (String) -> Unit = { target ->
        val dest = if (target == AppRoutes.LIBRARY) "${AppRoutes.LIBRARY}?tab=templates" else target
        navController.navigate(dest) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showTopLevelNav && !useNavRail) {
                    SunkitaBottomNavBar(
                        currentRoute = activeNavRoute,
                        onNavigate = navigateTopLevel,
                    )
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (showTopLevelNav && useNavRail) {
                    SunkitaNavigationRail(
                        currentRoute = activeNavRoute,
                        onNavigate = navigateTopLevel,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    val context = androidx.compose.ui.platform.LocalContext.current

                    NavHost(
                        navController = navController,
                        startDestination = AppRoutes.SPLASH,
                    ) {
                        composable(AppRoutes.SPLASH) {
                            SplashScreen(
                                isSeeded = isSeeded,
                                onContinue = {
                                    navController.navigate(AppRoutes.HOME) {
                                        popUpTo(AppRoutes.SPLASH) { inclusive = true }
                                    }
                                },
                            )
                        }

                        composable(AppRoutes.HOME) {
                            LandingScreen(
                                recentPlan = plans.firstOrNull(),
                                totalFoodCount = foods.size,
                                isSyncing = isSyncing,
                                onNewDietPlan = {
                                    viewModel.startNewPlan(BuilderTab.DETAILS)
                                    navController.navigate(AppRoutes.NEW_DIET_PLAN)
                                },
                                onOpenLibrary = { navigateTopLevel(AppRoutes.LIBRARY) },
                                onResumePlan = { planId ->
                                    viewModel.loadExistingPlan(planId, null)
                                    navController.navigate(AppRoutes.NEW_DIET_PLAN)
                                },
                                onOpenSyncSettings = { navigateTopLevel(AppRoutes.SETTINGS) },
                                onShowMessage = { viewModel.showMessage(it) },
                            )
                        }

                        composable(AppRoutes.DIET_PLANS) {
                            DietPlansScreen(
                                plans = plans,
                                isSyncing = isSyncing,
                                measurementSystem = settings.measurementSystem,
                                loadPlanDetails = { planId ->
                                    viewModel.getMealsForPlan(planId) to viewModel.getLabsForPlan(planId)
                                },
                                onLogoClick = { navigateTopLevel(AppRoutes.HOME) },
                                onSyncClick = { navigateTopLevel(AppRoutes.SETTINGS) },
                                onNewPlan = {
                                    viewModel.startNewPlan(BuilderTab.DETAILS)
                                    navController.navigate(AppRoutes.NEW_DIET_PLAN)
                                },
                                onOpenPlan = { planId ->
                                    viewModel.loadExistingPlan(planId, null)
                                    navController.navigate(AppRoutes.NEW_DIET_PLAN)
                                },
                                onPreviewPlanPdf = { planId ->
                                    viewModel.prepareSavedPlanPdfPreview(context, planId) {
                                        navController.navigate(AppRoutes.PDF_PREVIEW)
                                    }
                                },
                                onSharePlanPdf = { planId ->
                                    viewModel.shareSavedPlanPdf(context, planId)
                                },
                                onDeletePlan = { viewModel.deletePlan(it) },
                            )
                        }

                        composable(
                            route = "${AppRoutes.LIBRARY}?tab={tab}",
                            arguments = listOf(navArgument("tab") { type = NavType.StringType; defaultValue = "templates" }),
                        ) { entry ->
                            val tabArg = entry.arguments?.getString("tab") ?: "templates"
                            LibraryScreen(
                                templates = templates,
                                recipes = recipes,
                                initialTab = tabArg,
                                isSyncing = isSyncing,
                                loadIngredientsForRecipe = { id -> viewModel.getIngredientsForRecipe(id) },
                                onLogoClick = { navigateTopLevel(AppRoutes.HOME) },
                                onSyncClick = { navigateTopLevel(AppRoutes.SETTINGS) },
                                onNewTemplate = { navController.navigate("${AppRoutes.NEW_TEMPLATE}/0") },
                                onEditTemplate = { id -> navController.navigate("${AppRoutes.NEW_TEMPLATE}/$id") },
                                onCopyTemplate = { viewModel.duplicateTemplate(it) },
                                onShareTemplatePdf = { tpl -> viewModel.shareTemplatePdf(context, tpl) },
                                onDeleteTemplate = { id -> viewModel.deleteTemplate(id) },
                                onApplyTemplate = { tpl ->
                                    if (draft.patientName.isBlank() && draft.meals.isEmpty()) {
                                        viewModel.startNewPlan(BuilderTab.PLAN)
                                    }
                                    viewModel.applyTemplateToDraft(tpl)
                                    navController.navigate(AppRoutes.NEW_DIET_PLAN)
                                },
                                onNewRecipe = { navController.navigate("${AppRoutes.NEW_RECIPE}/0") },
                                onEditRecipe = { id -> navController.navigate("${AppRoutes.NEW_RECIPE}/$id") },
                                onShareRecipePdf = { id -> viewModel.shareRecipePdf(context, id) },
                                onDeleteRecipe = { id -> viewModel.deleteRecipe(context, id) },
                                onUseRecipe = { recipe ->
                                    if (draft.meals.isEmpty()) {
                                        viewModel.startNewPlan(BuilderTab.PLAN)
                                    }
                                    viewModel.addRecipeToActiveSlot(recipe, recipe.portionGrams.toDouble())
                                    viewModel.updateDraft { it.copy(activeTab = BuilderTab.PLAN) }
                                    navController.navigate(AppRoutes.NEW_DIET_PLAN)
                                },
                                onUseScaledRecipe = { recipe, scaleFactor, label ->
                                    if (draft.meals.isEmpty()) {
                                        viewModel.startNewPlan(BuilderTab.PLAN)
                                    }
                                    viewModel.addScaledRecipeToActiveSlot(recipe, scaleFactor, label)
                                    viewModel.updateDraft { it.copy(activeTab = BuilderTab.PLAN) }
                                    navController.navigate(AppRoutes.NEW_DIET_PLAN)
                                },
                                onSaveScaledRecipeCopy = { recipe, ings, targetKcal ->
                                    viewModel.saveScaledRecipeCopy(recipe, ings, targetKcal)
                                },
                                onImportPdf = { uri, onPreview ->
                                    viewModel.importLibraryPdfFromUri(context, uri, onPreview)
                                },
                                onConfirmImport = { payload, onComplete ->
                                    viewModel.confirmImportLibraryPayload(context, payload, onComplete)
                                },
                            )
                        }

                        composable(AppRoutes.SETTINGS) {
                            SettingsScreen(
                                settings = settings,
                                foodSources = foodSources,
                                totalFoodCount = foods.size,
                                planCount = plans.size,
                                isSyncing = isSyncing,
                                isBusyBackup = isBusyBackup,
                                onLogoClick = { navigateTopLevel(AppRoutes.HOME) },
                                onSyncNow = { viewModel.triggerSync() },
                                onSyncSource = { viewModel.triggerSync(it) },
                                onImportDataset = { sourceId, uri, fileName, replace ->
                                    viewModel.importDatasetFromUri(context, sourceId, uri, fileName, replace)
                                },
                                onSaveUsdaApiKey = { viewModel.setUsdaApiKey(it) },
                                onSaveCustomDatasetsUrl = { viewModel.setCustomDatasetsUrl(it) },
                                onToggleAutoSync = { viewModel.setAutoSync(it) },
                                onToggleHideLabs = { viewModel.setHideLabs(it) },
                                onToggleShowMacrosOnPdfDefault = { viewModel.setShowMacrosOnPdfDefault(it) },
                                onSaveDietitianProfile = { name, designation, phone, email ->
                                    viewModel.setDietitianProfile(name, designation, phone, email)
                                },
                                onEquationSelected = { viewModel.setDefaultEquation(it) },
                                onMeasurementSystemSelected = { viewModel.setMeasurementSystem(it) },
                                onThemeModeSelected = { viewModel.setThemeMode(it) },
                                onToggleDynamicColor = { viewModel.setUseDynamicColor(it) },
                                onToggleBiometricLock = { viewModel.setBiometricLockEnabled(it) },
                                onRequestEnableLock = onRequestEnableLock,
                                onExportBackup = { uri, passphrase ->
                                    viewModel.exportEncryptedBackup(context, uri, passphrase)
                                },
                                onDecryptBackup = { uri, passphrase, onResult ->
                                    viewModel.decryptBackupFile(context, uri, passphrase, onResult)
                                },
                                onConfirmRestore = { snapshot ->
                                    viewModel.applyBackupRestore(snapshot)
                                },
                                isCheckingUpdates = isCheckingUpdates,
                                availableUpdate = availableUpdate,
                                onCheckForUpdates = { viewModel.checkForUpdates() },
                                onDismissUpdate = { viewModel.dismissUpdateDialog() },
                                onShowMessage = { viewModel.showMessage(it) },
                            )
                        }

                        composable(AppRoutes.NEW_DIET_PLAN) {
                            NewDietPlanScreen(
                                draft = draft,
                                foods = foods,
                                recipes = recipes,
                                isSyncing = isSyncing,
                                viewModel = viewModel,
                                measurementSystem = settings.measurementSystem,
                                onLogoClick = { navigateTopLevel(AppRoutes.HOME) },
                                onSyncClick = { navigateTopLevel(AppRoutes.SETTINGS) },
                                onBackToPlans = { navController.popBackStack() },
                                onOpenTemplates = {
                                    navController.navigate("${AppRoutes.LIBRARY}?tab=templates")
                                },
                                onSaveAsTemplate = {
                                    navController.navigate("${AppRoutes.NEW_TEMPLATE}/0")
                                },
                                onPreviewPdf = {
                                    viewModel.prepareDraftPdfPreview(context) {
                                        navController.navigate(AppRoutes.PDF_PREVIEW)
                                    }
                                },
                                onOpenSyncSettings = { navigateTopLevel(AppRoutes.SETTINGS) },
                            )
                        }

                        composable(AppRoutes.PDF_PREVIEW) {
                            val payload = pdfPreview
                            if (payload != null) {
                                PdfPreviewScreen(
                                    pdfFile = payload.file,
                                    patientName = payload.patientName,
                                    opdId = payload.opdId,
                                    onBack = {
                                        viewModel.clearPdfPreview()
                                        navController.popBackStack()
                                    },
                                    onMessage = { viewModel.showMessage(it) },
                                )
                            } else {
                                LaunchedEffect(Unit) { navController.popBackStack() }
                            }
                        }

                        composable(
                            route = "${AppRoutes.NEW_TEMPLATE}/{id}",
                            arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L }),
                        ) { entry ->
                            val id = entry.arguments?.getLong("id") ?: 0L
                            NewTemplateScreen(
                                templateId = id,
                                isSyncing = isSyncing,
                                viewModel = viewModel,
                                onLogoClick = { navigateTopLevel(AppRoutes.HOME) },
                                onSyncClick = { navigateTopLevel(AppRoutes.SETTINGS) },
                                onDone = { navController.popBackStack() },
                            )
                        }

                        composable(
                            route = "${AppRoutes.NEW_RECIPE}/{id}",
                            arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L }),
                        ) { entry ->
                            val id = entry.arguments?.getLong("id") ?: 0L
                            NewRecipeScreen(
                                recipeId = id,
                                foods = foods,
                                isSyncing = isSyncing,
                                viewModel = viewModel,
                                onLogoClick = { navigateTopLevel(AppRoutes.HOME) },
                                onSyncClick = { navigateTopLevel(AppRoutes.SETTINGS) },
                                onDone = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }
}
