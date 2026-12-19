package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.BuilderTab
import com.example.ui.SunkitaViewModel
import com.example.ui.components.AppRoutes
import com.example.ui.components.SunkitaBottomNavBar
import com.example.ui.screens.DietPlansScreen
import com.example.ui.screens.LandingScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NewDietPlanScreen
import com.example.ui.screens.NewRecipeScreen
import com.example.ui.screens.NewTemplateScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.SunkitaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SunkitaTheme {
                SunkitaApp()
            }
        }
    }
}

@Composable
private fun SunkitaApp(viewModel: SunkitaViewModel = viewModel()) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val isSeeded by viewModel.isSeeded.collectAsStateWithLifecycle()
    val foods by viewModel.foods.collectAsStateWithLifecycle()
    val plans by viewModel.plans.collectAsStateWithLifecycle()
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    val recipes by viewModel.recipes.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: AppRoutes.SPLASH
    val showBottomBar = currentRoute in setOf(
        AppRoutes.HOME,
        AppRoutes.DIET_PLANS,
        "${AppRoutes.LIBRARY}?tab={tab}",
        AppRoutes.LIBRARY,
        AppRoutes.SETTINGS,
    )

    val navigateTopLevel: (String) -> Unit = { target ->
        val dest = if (target == AppRoutes.LIBRARY) "${AppRoutes.LIBRARY}?tab=templates" else target
        navController.navigate(dest) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                val activeNavRoute = when {
                    currentRoute.startsWith(AppRoutes.LIBRARY) -> AppRoutes.LIBRARY
                    else -> currentRoute
                }
                SunkitaBottomNavBar(
                    currentRoute = activeNavRoute,
                    onNavigate = navigateTopLevel,
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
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
                        isSyncing = isSyncing,
                        onNewDietPlan = {
                            viewModel.startNewPlan(BuilderTab.DETAILS)
                            navController.navigate(AppRoutes.NEW_DIET_PLAN)
                        },
                        onOpenLibrary = { navigateTopLevel(AppRoutes.LIBRARY) },
                        onResumePlan = { planId ->
                            viewModel.loadExistingPlan(planId, BuilderTab.PLAN)
                            navController.navigate(AppRoutes.NEW_DIET_PLAN)
                        },
                        onOpenSyncSettings = { navigateTopLevel(AppRoutes.SETTINGS) },
                    )
                }

                composable(AppRoutes.DIET_PLANS) {
                    DietPlansScreen(
                        plans = plans,
                        isSyncing = isSyncing,
                        onLogoClick = { navigateTopLevel(AppRoutes.HOME) },
                        onSyncClick = { navigateTopLevel(AppRoutes.SETTINGS) },
                        onNewPlan = {
                            viewModel.startNewPlan(BuilderTab.DETAILS)
                            navController.navigate(AppRoutes.NEW_DIET_PLAN)
                        },
                        onOpenPlan = { planId ->
                            viewModel.loadExistingPlan(planId, BuilderTab.PLAN)
                            navController.navigate(AppRoutes.NEW_DIET_PLAN)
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
                        onLogoClick = { navigateTopLevel(AppRoutes.HOME) },
                        onSyncClick = { navigateTopLevel(AppRoutes.SETTINGS) },
                        onNewTemplate = { navController.navigate("${AppRoutes.NEW_TEMPLATE}/0") },
                        onEditTemplate = { id -> navController.navigate("${AppRoutes.NEW_TEMPLATE}/$id") },
                        onCopyTemplate = { viewModel.duplicateTemplate(it) },
                        onApplyTemplate = { tpl ->
                            if (draft.patientName.isBlank() && draft.meals.isEmpty()) {
                                viewModel.startNewPlan(BuilderTab.PLAN)
                            }
                            viewModel.applyTemplateToDraft(tpl)
                            navController.navigate(AppRoutes.NEW_DIET_PLAN)
                        },
                        onNewRecipe = { navController.navigate("${AppRoutes.NEW_RECIPE}/0") },
                        onEditRecipe = { id -> navController.navigate("${AppRoutes.NEW_RECIPE}/$id") },
                        onUseRecipe = { recipe ->
                            if (draft.meals.isEmpty()) {
                                viewModel.startNewPlan(BuilderTab.PLAN)
                            }
                            viewModel.addRecipeToActiveSlot(recipe, recipe.portionGrams.toDouble())
                            viewModel.updateDraft { it.copy(activeTab = BuilderTab.PLAN) }
                            navController.navigate(AppRoutes.NEW_DIET_PLAN)
                        },
                    )
                }

                composable(AppRoutes.SETTINGS) {
                    SettingsScreen(
                        settings = settings,
                        planCount = plans.size,
                        isSyncing = isSyncing,
                        onLogoClick = { navigateTopLevel(AppRoutes.HOME) },
                        onSyncNow = { viewModel.triggerSync() },
                        onToggleAutoSync = { viewModel.setAutoSync(it) },
                        onToggleHideLabs = { viewModel.setHideLabs(it) },
                        onEquationSelected = { viewModel.setDefaultEquation(it) },
                    )
                }

                composable(AppRoutes.NEW_DIET_PLAN) {
                    NewDietPlanScreen(
                        draft = draft,
                        foods = foods,
                        recipes = recipes,
                        isSyncing = isSyncing,
                        viewModel = viewModel,
                        onLogoClick = { navigateTopLevel(AppRoutes.HOME) },
                        onSyncClick = { navigateTopLevel(AppRoutes.SETTINGS) },
                        onBackToPlans = {
                            navController.popBackStack()
                        },
                        onOpenTemplates = {
                            navController.navigate("${AppRoutes.LIBRARY}?tab=templates")
                        },
                        onSaveAsTemplate = {
                            navController.navigate("${AppRoutes.NEW_TEMPLATE}/0")
                        },
                    )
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
